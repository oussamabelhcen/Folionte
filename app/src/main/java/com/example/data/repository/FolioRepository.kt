package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.i18n.AppLanguage
import com.example.data.local.EntityMapper.toDomain
import com.example.data.local.EntityMapper.toEntity
import com.example.data.local.MindMapDao
import com.example.data.local.NoteDao
import com.example.data.local.NoteTemplateDao
import com.example.data.local.TaskDao
import com.example.data.model.AutoBackupState
import com.example.data.model.BackupRestoreMode
import com.example.data.model.ChecklistItem
import com.example.data.model.NoteColor
import com.example.data.model.NoteRecord
import com.example.data.model.NoteTemplate
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecord
import com.example.data.model.TaskRepeat
import com.example.data.model.UserPreferencesSnapshot
import com.example.data.model.WorkspaceBackupData
import com.example.util.CalendarDate
import com.example.util.VoiceInputLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.folioPrefsDataStore by preferencesDataStore(name = "folio_settings")

class ThemePreferencesRepository(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("is_dark_mode")
    private val focusWorkMinutesKey = intPreferencesKey("focus_work_minutes")
    private val focusBreakMinutesKey = intPreferencesKey("focus_break_minutes")
    private val languageCodeKey = stringPreferencesKey("language_code")
    private val voiceLanguageTagKey = stringPreferencesKey("voice_input_language_tag")
    private val appLockEnabledKey = booleanPreferencesKey("app_lock_enabled")
    private val autoBackupFolderUriKey = stringPreferencesKey("auto_backup_folder_uri")
    private val autoBackupFolderNameKey = stringPreferencesKey("auto_backup_folder_name")
    private val autoBackupLastAtKey = longPreferencesKey("auto_backup_last_at")
    private val autoBackupLastErrorKey = stringPreferencesKey("auto_backup_last_error")
    private val autoBackupPromptedKey = booleanPreferencesKey("auto_backup_prompted")

    val isDarkMode: Flow<Boolean?> = context.folioPrefsDataStore.data.map { prefs ->
        prefs[darkModeKey]
    }

    val language: Flow<AppLanguage> = context.folioPrefsDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[languageCodeKey])
    }

    val voiceInputLanguage: Flow<VoiceInputLanguage> = context.folioPrefsDataStore.data.map { prefs ->
        val appLang = AppLanguage.fromCode(prefs[languageCodeKey])
        VoiceInputLanguage.resolve(prefs[voiceLanguageTagKey], appLang)
    }

    val appLockEnabled: Flow<Boolean> = context.folioPrefsDataStore.data.map { prefs ->
        prefs[appLockEnabledKey] ?: false
    }

    val autoBackupState: Flow<AutoBackupState> = context.folioPrefsDataStore.data.map { prefs ->
        AutoBackupState(
            folderUri = prefs[autoBackupFolderUriKey]?.takeIf { it.isNotBlank() },
            folderDisplayName = prefs[autoBackupFolderNameKey]?.takeIf { it.isNotBlank() },
            lastBackupAtMillis = prefs[autoBackupLastAtKey],
            lastError = prefs[autoBackupLastErrorKey]?.takeIf { it.isNotBlank() },
            isPrompted = prefs[autoBackupPromptedKey] ?: false,
            isLoaded = true
        )
    }

    val preferencesSnapshot: Flow<UserPreferencesSnapshot> = context.folioPrefsDataStore.data.map { prefs ->
        UserPreferencesSnapshot(
            isDarkMode = prefs[darkModeKey],
            focusWorkMinutes = (prefs[focusWorkMinutesKey] ?: 25).coerceIn(1, 120),
            focusBreakMinutes = (prefs[focusBreakMinutesKey] ?: 5).coerceIn(1, 60),
            languageCode = AppLanguage.fromCode(prefs[languageCodeKey]).code,
            voiceInputLanguageTag = prefs[voiceLanguageTagKey]?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun getSnapshotOnce(): UserPreferencesSnapshot = preferencesSnapshot.first()

    suspend fun getAutoBackupFolderUriOnce(): String? =
        context.folioPrefsDataStore.data.first()[autoBackupFolderUriKey]?.takeIf { it.isNotBlank() }

    suspend fun setDarkMode(isDark: Boolean) {
        context.folioPrefsDataStore.edit { prefs ->
            prefs[darkModeKey] = isDark
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.folioPrefsDataStore.edit { prefs ->
            prefs[languageCodeKey] = language.code
        }
    }

    suspend fun setVoiceInputLanguage(voiceLanguage: VoiceInputLanguage) {
        context.folioPrefsDataStore.edit { prefs ->
            prefs[voiceLanguageTagKey] = voiceLanguage.localeTag
        }
    }

    suspend fun setAutoBackupFolder(folderUri: String, displayName: String) {
        context.folioPrefsDataStore.edit { prefs ->
            prefs[autoBackupFolderUriKey] = folderUri
            prefs[autoBackupFolderNameKey] = displayName
            prefs[autoBackupPromptedKey] = true
            prefs.remove(autoBackupLastErrorKey)
        }
    }

    suspend fun markAutoBackupPrompted() {
        context.folioPrefsDataStore.edit { prefs ->
            prefs[autoBackupPromptedKey] = true
        }
    }

    suspend fun recordAutoBackupSuccess(timestampMillis: Long) {
        context.folioPrefsDataStore.edit { prefs ->
            prefs[autoBackupLastAtKey] = timestampMillis
            prefs.remove(autoBackupLastErrorKey)
        }
    }

    suspend fun recordAutoBackupError(errorMessage: String) {
        context.folioPrefsDataStore.edit { prefs ->
            prefs[autoBackupLastErrorKey] = errorMessage
        }
    }

    suspend fun setFocusDurations(workMinutes: Int, breakMinutes: Int) {
        context.folioPrefsDataStore.edit { prefs ->
            prefs[focusWorkMinutesKey] = workMinutes.coerceIn(1, 120)
            prefs[focusBreakMinutesKey] = breakMinutes.coerceIn(1, 60)
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(SECURITY_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, enabled)
            .apply()
        context.folioPrefsDataStore.edit { prefs ->
            prefs[appLockEnabledKey] = enabled
        }
    }

    suspend fun applyPreferencesSnapshot(snapshot: UserPreferencesSnapshot) {
        context.folioPrefsDataStore.edit { prefs ->
            if (snapshot.isDarkMode != null) {
                prefs[darkModeKey] = snapshot.isDarkMode
            }
            prefs[focusWorkMinutesKey] = snapshot.focusWorkMinutes.coerceIn(1, 120)
            prefs[focusBreakMinutesKey] = snapshot.focusBreakMinutes.coerceIn(1, 60)
            prefs[languageCodeKey] = AppLanguage.fromCode(snapshot.languageCode).code
            val voiceLang = VoiceInputLanguage.fromTag(snapshot.voiceInputLanguageTag)
            if (voiceLang != null) {
                prefs[voiceLanguageTagKey] = voiceLang.localeTag
            }
        }
    }

    companion object {
        const val SECURITY_PREFS_NAME = "folio_security_prefs"
        const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"

        fun isAppLockEnabledSync(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(SECURITY_PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_APP_LOCK_ENABLED, false)
        }
    }
}

class FolioRepository(
    private val noteDao: NoteDao,
    private val taskDao: TaskDao,
    private val mindMapDao: MindMapDao,
    private val noteTemplateDao: NoteTemplateDao
) {
    val allNotes: Flow<List<NoteRecord>> = noteDao.observeAllNotes().map { list ->
        list.map { it.toDomain() }
    }

    val allTasks: Flow<List<TaskRecord>> = taskDao.observeAllTasks().map { list ->
        list.map { it.toDomain() }
    }

    val allMindMapBoards: Flow<List<com.example.data.model.MindMapBoard>> =
        mindMapDao.observeAllBoards().map { list ->
            list.map { it.toDomain() }
        }

    val customNoteTemplates: Flow<List<NoteTemplate>> =
        noteTemplateDao.observeAllTemplates().map { list ->
            list.map { it.toDomain() }
        }

    suspend fun saveCustomTemplate(template: NoteTemplate) {
        noteTemplateDao.upsertTemplate(template.toEntity())
    }

    suspend fun deleteCustomTemplate(templateId: String) {
        noteTemplateDao.deleteTemplateById(templateId)
    }

    companion object {
        val BUILT_IN_TEMPLATES: List<NoteTemplate> = listOf(
            NoteTemplate(
                id = "builtin_project_plan",
                name = "Project Plan",
                description = "Goals, Milestones checklist, Resources & Notes",
                title = "Project Plan",
                content = """
                    # Goals
                    - Define primary objective and success metrics
                    - Target delivery window

                    ## Resources
                    - Specs, references, and key collaborators

                    ## Notes
                    - Open questions and risks to track
                """.trimIndent(),
                folder = "Work",
                tags = listOf("project", "plan"),
                color = NoteColor.SKY,
                checklistItems = listOf(
                    "Kickoff & scope alignment",
                    "Complete first working milestone",
                    "Design & stakeholder review",
                    "Final launch verification"
                ),
                isBuiltIn = true
            ),
            NoteTemplate(
                id = "builtin_daily_review",
                name = "Daily Review",
                description = "Top 3 Priorities, Wins & Tomorrow's focus",
                title = "Daily Review",
                content = """
                    # Daily Reflection

                    ## Wins Today
                    - Something that went well today
                    - Progress made on key goals

                    ## Tomorrow's Focus
                    - The single most important outcome for tomorrow
                """.trimIndent(),
                folder = "Personal",
                tags = listOf("daily", "review"),
                color = NoteColor.SUNBEAM,
                checklistItems = listOf(
                    "Top Priority #1",
                    "Top Priority #2",
                    "Top Priority #3"
                ),
                isBuiltIn = true
            ),
            NoteTemplate(
                id = "builtin_meeting_notes",
                name = "Meeting Notes",
                description = "Attendees, Key Points & Action Items checklist",
                title = "Meeting Notes",
                content = """
                    # Meeting Overview
                    **Attendees:** 

                    ## Key Points
                    - Context and agenda highlights
                    - Decisions agreed upon
                """.trimIndent(),
                folder = "Work",
                tags = listOf("meeting"),
                color = NoteColor.SAGE,
                checklistItems = listOf(
                    "Follow up on assigned action items",
                    "Share meeting summary with attendees"
                ),
                isBuiltIn = true
            )
        )
    }

    /**
     * Saves a note and keeps any linked/dated checklist items synchronized
     * with the unified Tasks table so Notes, Tasks, and Calendar always reflect live changes.
     */
    suspend fun saveNote(note: NoteRecord) {
        val now = System.currentTimeMillis()
        val existingLinkedTasks = taskDao.getTasksForNote(note.id)
        val existingByChecklistId = existingLinkedTasks
            .filter { it.sourceChecklistItemId != null }
            .associateBy { it.sourceChecklistItemId!! }

        val updatedChecklist = note.checklist.map { item ->
            val shouldSync = item.linkedTaskId != null || item.dueDateEpochDay != null
            if (!shouldSync || item.text.isBlank()) {
                item
            } else {
                val existingTask = item.linkedTaskId?.let { taskDao.getTaskById(it) }
                    ?: existingByChecklistId[item.id]
                val taskId = existingTask?.id ?: item.linkedTaskId ?: UUID.randomUUID().toString()
                val syncedTask = if (existingTask != null) {
                    existingTask.toDomain().copy(
                        title = item.text.trim(),
                        dueDateEpochDay = item.dueDateEpochDay ?: existingTask.dueDateEpochDay,
                        dueTimeMinutes = item.dueTimeMinutes ?: existingTask.dueTimeMinutes,
                        isCompleted = item.isChecked,
                        sourceNoteId = note.id,
                        sourceNoteTitle = note.title.ifBlank { "Untitled Note" },
                        sourceChecklistItemId = item.id,
                        category = note.folder.ifBlank { "Notes" },
                        updatedAt = now
                    )
                } else {
                    TaskRecord(
                        id = taskId,
                        title = item.text.trim(),
                        description = "Synced from note \"${note.title.ifBlank { "Untitled Note" }}\"",
                        dueDateEpochDay = item.dueDateEpochDay,
                        dueTimeMinutes = item.dueTimeMinutes,
                        priority = TaskPriority.MEDIUM,
                        category = note.folder.ifBlank { "Notes" },
                        isCompleted = item.isChecked,
                        sourceNoteId = note.id,
                        sourceNoteTitle = note.title.ifBlank { "Untitled Note" },
                        sourceChecklistItemId = item.id,
                        createdAt = now,
                        updatedAt = now
                    )
                }
                if (existingTask != null) {
                    persistTaskWithRecurrence(
                        previous = existingTask.toDomain(),
                        updated = syncedTask,
                        now = now
                    )
                } else {
                    taskDao.upsertTask(syncedTask.toEntity())
                }
                item.copy(linkedTaskId = taskId)
            }
        }

        // Remove orphaned checklist-synced tasks if checklist item was removed or unlinked
        val activeLinkedTaskIds = updatedChecklist.mapNotNull { it.linkedTaskId }.toSet()
        existingLinkedTasks
            .filter { it.sourceChecklistItemId != null && it.id !in activeLinkedTaskIds }
            .forEach { taskDao.deleteTaskById(it.id) }

        val finalNote = note.copy(
            checklist = updatedChecklist,
            updatedAt = now
        )
        noteDao.upsertNote(finalNote.toEntity())
    }

    suspend fun toggleNotePin(noteId: String) {
        val current = noteDao.getNoteById(noteId)?.toDomain() ?: return
        noteDao.upsertNote(
            current.copy(
                isPinned = !current.isPinned,
                updatedAt = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun toggleNoteArchive(noteId: String) {
        val current = noteDao.getNoteById(noteId)?.toDomain() ?: return
        noteDao.upsertNote(
            current.copy(
                isArchived = !current.isArchived,
                isPinned = if (!current.isArchived) false else current.isPinned,
                updatedAt = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun toggleChecklistItemOnCard(noteId: String, itemId: String) {
        val current = noteDao.getNoteById(noteId)?.toDomain() ?: return
        val updatedChecklist = current.checklist.map { item ->
            if (item.id == itemId) item.copy(isChecked = !item.isChecked) else item
        }
        saveNote(current.copy(checklist = updatedChecklist))
    }

    suspend fun convertChecklistItemToTask(
        note: NoteRecord,
        itemId: String,
        dueDateEpochDay: Long?,
        dueTimeMinutes: Int?,
        priority: TaskPriority
    ): NoteRecord {
        val now = System.currentTimeMillis()
        val item = note.checklist.find { it.id == itemId } ?: return note
        val taskId = item.linkedTaskId ?: UUID.randomUUID().toString()
        val existingTask = taskDao.getTaskById(taskId)?.toDomain()

        val task = (existingTask ?: TaskRecord(
            id = taskId,
            title = item.text.trim().ifBlank { "Untitled checklist item" },
            description = "Created from note \"${note.title.ifBlank { "Untitled Note" }}\"",
            createdAt = now
        )).copy(
            title = item.text.trim().ifBlank { "Untitled checklist item" },
            dueDateEpochDay = dueDateEpochDay,
            dueTimeMinutes = dueTimeMinutes,
            priority = priority,
            category = note.folder.ifBlank { "Notes" },
            isCompleted = item.isChecked,
            sourceNoteId = note.id,
            sourceNoteTitle = note.title.ifBlank { "Untitled Note" },
            sourceChecklistItemId = item.id,
            updatedAt = now
        )
        taskDao.upsertTask(task.toEntity())

        val updatedChecklist = note.checklist.map { current ->
            if (current.id == itemId) {
                current.copy(
                    dueDateEpochDay = dueDateEpochDay,
                    dueTimeMinutes = dueTimeMinutes,
                    linkedTaskId = taskId
                )
            } else {
                current
            }
        }
        val updatedNote = note.copy(checklist = updatedChecklist, updatedAt = now)
        noteDao.upsertNote(updatedNote.toEntity())
        return updatedNote
    }

    suspend fun deleteNote(noteId: String) {
        noteDao.deleteNoteById(noteId)
        taskDao.deleteTasksForNote(noteId)
    }

    suspend fun saveTask(task: TaskRecord) {
        val now = System.currentTimeMillis()
        val existing = taskDao.getTaskById(task.id)?.toDomain()
        val normalizedRepeat = if (task.dueDateEpochDay == null) TaskRepeat.NONE else task.repeat
        val normalizedAnchorDay = when {
            normalizedRepeat != TaskRepeat.MONTHLY || task.dueDateEpochDay == null -> null
            existing == null ||
                existing.dueDateEpochDay != task.dueDateEpochDay ||
                existing.repeat != TaskRepeat.MONTHLY -> CalendarDate.fromEpochDay(task.dueDateEpochDay).day
            else -> existing.repeatAnchorDay ?: CalendarDate.fromEpochDay(task.dueDateEpochDay).day
        }
        val normalized = task.copy(
            repeat = normalizedRepeat,
            repeatAnchorDay = normalizedAnchorDay,
            nextOccurrenceCreated = existing?.nextOccurrenceCreated ?: task.nextOccurrenceCreated,
            updatedAt = now
        )
        val persisted = persistTaskWithRecurrence(
            previous = existing,
            updated = normalized,
            now = now
        )
        syncTaskBackToSourceNote(persisted)
    }

    suspend fun toggleTaskCompletion(taskId: String) {
        val existing = taskDao.getTaskById(taskId)?.toDomain() ?: return
        val now = System.currentTimeMillis()
        val toggled = existing.copy(
            isCompleted = !existing.isCompleted,
            updatedAt = now
        )
        val persisted = persistTaskWithRecurrence(
            previous = existing,
            updated = toggled,
            now = now
        )
        syncTaskBackToSourceNote(persisted)
    }

    private suspend fun persistTaskWithRecurrence(
        previous: TaskRecord?,
        updated: TaskRecord,
        now: Long
    ): TaskRecord {
        val newlyCompleted = updated.isCompleted && previous?.isCompleted != true
        val dueEpochDay = updated.dueDateEpochDay
        val shouldSpawnNext = newlyCompleted &&
            updated.repeat != TaskRepeat.NONE &&
            dueEpochDay != null &&
            !updated.nextOccurrenceCreated

        if (!shouldSpawnNext) {
            taskDao.upsertTask(updated.toEntity())
            return updated
        }

        val (nextDueEpochDay, nextAnchorDay) = computeNextRecurringDueDate(
            currentDueEpochDay = dueEpochDay!!,
            repeat = updated.repeat,
            anchorDay = updated.repeatAnchorDay
        )
        val completedRecord = updated.copy(
            nextOccurrenceCreated = true,
            updatedAt = now
        )
        val nextOccurrence = TaskRecord(
            id = UUID.randomUUID().toString(),
            title = updated.title,
            description = updated.description,
            dueDateEpochDay = nextDueEpochDay,
            dueTimeMinutes = updated.dueTimeMinutes,
            priority = updated.priority,
            category = updated.category,
            subtasks = updated.subtasks.map { sub ->
                sub.copy(
                    id = UUID.randomUUID().toString(),
                    isCompleted = false
                )
            },
            isCompleted = false,
            repeat = updated.repeat,
            repeatAnchorDay = nextAnchorDay,
            nextOccurrenceCreated = false,
            sourceNoteId = null,
            sourceNoteTitle = null,
            sourceChecklistItemId = null,
            createdAt = now,
            updatedAt = now
        )
        taskDao.upsertTasks(listOf(completedRecord.toEntity(), nextOccurrence.toEntity()))
        return completedRecord
    }

    private fun computeNextRecurringDueDate(
        currentDueEpochDay: Long,
        repeat: TaskRepeat,
        anchorDay: Int?,
        today: CalendarDate = CalendarDate.today()
    ): Pair<Long, Int?> {
        val todayEpoch = today.toEpochDay()
        val baseDate = CalendarDate.fromEpochDay(currentDueEpochDay)
        return when (repeat) {
            TaskRepeat.NONE -> currentDueEpochDay to null
            TaskRepeat.DAILY -> {
                val stepped = currentDueEpochDay + 1L
                val nextEpoch = if (stepped > todayEpoch) stepped else todayEpoch + 1L
                nextEpoch to null
            }
            TaskRepeat.WEEKLY -> {
                var nextEpoch = currentDueEpochDay + 7L
                if (nextEpoch <= todayEpoch) {
                    val daysBehind = todayEpoch - nextEpoch
                    val weeksToAdd = (daysBehind / 7L) + 1L
                    nextEpoch += weeksToAdd * 7L
                }
                nextEpoch to null
            }
            TaskRepeat.MONTHLY -> {
                val originalDay = (anchorDay ?: baseDate.day).coerceIn(1, 31)
                var monthOffset = 1
                var candidate = addMonthsClamped(baseDate, monthOffset, originalDay)
                while (candidate.toEpochDay() <= todayEpoch) {
                    monthOffset++
                    candidate = addMonthsClamped(baseDate, monthOffset, originalDay)
                }
                candidate.toEpochDay() to originalDay
            }
        }
    }

    private fun addMonthsClamped(base: CalendarDate, monthsToAdd: Int, anchorDay: Int): CalendarDate {
        val totalMonths = (base.year * 12 + (base.month - 1)) + monthsToAdd
        val newYear = Math.floorDiv(totalMonths, 12)
        val newMonth = Math.floorMod(totalMonths, 12) + 1
        val clampedDay = anchorDay.coerceAtMost(CalendarDate.daysInMonth(newYear, newMonth))
        return CalendarDate(newYear, newMonth, clampedDay)
    }

    suspend fun toggleSubtask(taskId: String, subtaskId: String) {
        val existing = taskDao.getTaskById(taskId)?.toDomain() ?: return
        val updatedSubtasks = existing.subtasks.map { sub ->
            if (sub.id == subtaskId) sub.copy(isCompleted = !sub.isCompleted) else sub
        }
        taskDao.upsertTask(
            existing.copy(
                subtasks = updatedSubtasks,
                updatedAt = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun deleteTask(taskId: String) {
        val existing = taskDao.getTaskById(taskId)?.toDomain()
        taskDao.deleteTaskById(taskId)
        // Unlink from source note checklist if applicable
        if (existing?.sourceNoteId != null && existing.sourceChecklistItemId != null) {
            val sourceNote = noteDao.getNoteById(existing.sourceNoteId)?.toDomain()
            if (sourceNote != null) {
                val updatedChecklist = sourceNote.checklist.map { item ->
                    if (item.id == existing.sourceChecklistItemId) {
                        item.copy(linkedTaskId = null, dueDateEpochDay = null, dueTimeMinutes = null)
                    } else item
                }
                noteDao.upsertNote(
                    sourceNote.copy(
                        checklist = updatedChecklist,
                        updatedAt = System.currentTimeMillis()
                    ).toEntity()
                )
            }
        }
    }

    private suspend fun syncTaskBackToSourceNote(task: TaskRecord) {
        val noteId = task.sourceNoteId ?: return
        val checklistItemId = task.sourceChecklistItemId ?: return
        val sourceNote = noteDao.getNoteById(noteId)?.toDomain() ?: return
        val updatedChecklist = sourceNote.checklist.map { item ->
            if (item.id == checklistItemId) {
                item.copy(
                    text = task.title,
                    isChecked = task.isCompleted,
                    dueDateEpochDay = task.dueDateEpochDay,
                    dueTimeMinutes = task.dueTimeMinutes,
                    linkedTaskId = task.id
                )
            } else {
                item
            }
        }
        noteDao.upsertNote(
            sourceNote.copy(
                checklist = updatedChecklist,
                updatedAt = System.currentTimeMillis()
            ).toEntity()
        )
    }

    // --- Mind Map Studio Operations ---

    suspend fun saveMindMapBoard(board: com.example.data.model.MindMapBoard) {
        mindMapDao.upsertBoard(
            board.copy(updatedAt = System.currentTimeMillis()).toEntity()
        )
    }

    suspend fun duplicateMindMapBoard(boardId: String): com.example.data.model.MindMapBoard? {
        val source = mindMapDao.getBoardById(boardId)?.toDomain() ?: return null
        val now = System.currentTimeMillis()
        val idMap = source.nodes.associate { it.id to UUID.randomUUID().toString() }
        val clonedNodes = source.nodes.map { node ->
            node.copy(
                id = idMap.getValue(node.id),
                parentId = node.parentId?.let { idMap[it] },
                linkedTaskId = null // Fresh copy starts unlinked from existing tasks
            )
        }
        val copyBoard = source.copy(
            id = UUID.randomUUID().toString(),
            title = "${source.title} (Copy)",
            nodes = clonedNodes,
            createdAt = now,
            updatedAt = now
        )
        mindMapDao.upsertBoard(copyBoard.toEntity())
        return copyBoard
    }

    suspend fun deleteMindMapBoard(boardId: String) {
        mindMapDao.deleteBoardById(boardId)
    }

    suspend fun convertMindMapNodeToTask(
        boardId: String,
        nodeId: String,
        title: String,
        dueDateEpochDay: Long?,
        dueTimeMinutes: Int?,
        priority: TaskPriority
    ): TaskRecord? {
        val board = mindMapDao.getBoardById(boardId)?.toDomain() ?: return null
        val node = board.nodes.find { it.id == nodeId } ?: return null
        val now = System.currentTimeMillis()
        val taskId = node.linkedTaskId ?: UUID.randomUUID().toString()
        val existingTask = taskDao.getTaskById(taskId)?.toDomain()

        val finalTask = (existingTask ?: TaskRecord(
            id = taskId,
            title = title.trim().ifBlank { node.text },
            description = "From Mind Map \"${board.title}\"",
            createdAt = now
        )).copy(
            title = title.trim().ifBlank { node.text },
            dueDateEpochDay = dueDateEpochDay,
            dueTimeMinutes = dueTimeMinutes,
            priority = priority,
            category = board.title.ifBlank { "Mind Map" },
            updatedAt = now
        )
        taskDao.upsertTask(finalTask.toEntity())

        val updatedNodes = board.nodes.map { current ->
            if (current.id == nodeId) current.copy(linkedTaskId = taskId) else current
        }
        mindMapDao.upsertBoard(board.copy(nodes = updatedNodes, updatedAt = now).toEntity())
        return finalTask
    }

    suspend fun exportMindMapAsNote(board: com.example.data.model.MindMapBoard): NoteRecord {
        val now = System.currentTimeMillis()
        val root = board.nodes.firstOrNull { it.parentId == null } ?: board.nodes.firstOrNull()
        val childrenByParent = board.nodes.groupBy { it.parentId }

        val contentLines = mutableListOf<String>()
        val checklistItems = mutableListOf<ChecklistItem>()

        fun decorate(node: com.example.data.model.MindMapNode): String {
            val statusPrefix = if (node.status.emoji.isNotEmpty()) "${node.status.emoji} " else ""
            val linkSuffix = if (!node.linkUrl.isNullOrBlank()) " (${node.linkUrl})" else ""
            return "$statusPrefix${node.text}$linkSuffix"
        }

        fun traverse(node: com.example.data.model.MindMapNode, depth: Int) {
            val kids = childrenByParent[node.id].orEmpty().sortedBy { it.orderIndex }
            val label = decorate(node)
            when (depth) {
                0 -> {
                    contentLines.add("# $label")
                }
                1 -> {
                    contentLines.add("")
                    contentLines.add("## $label")
                    if (kids.isEmpty()) {
                        checklistItems.add(
                            ChecklistItem(
                                text = label,
                                isChecked = node.status == com.example.data.model.NodeStatus.DONE,
                                linkedTaskId = node.linkedTaskId
                            )
                        )
                    }
                }
                else -> {
                    val indent = "  ".repeat((depth - 2).coerceAtLeast(0))
                    contentLines.add("$indent- $label")
                    if (kids.isEmpty()) {
                        val prefix = if (depth > 2) "↳ " else ""
                        checklistItems.add(
                            ChecklistItem(
                                text = "$prefix$label",
                                isChecked = node.status == com.example.data.model.NodeStatus.DONE,
                                linkedTaskId = node.linkedTaskId
                            )
                        )
                    }
                }
            }
            kids.forEach { child -> traverse(child, depth + 1) }
        }

        if (root != null) {
            traverse(root, 0)
        }

        val exportedNote = NoteRecord(
            title = board.title.ifBlank { root?.text ?: "Mind Map Outline" },
            content = contentLines.joinToString("\n").trim(),
            folder = "Ideas",
            tags = listOf("mindmap"),
            color = com.example.data.model.NoteColor.LAVENDER,
            checklist = checklistItems,
            createdAt = now,
            updatedAt = now
        )
        noteDao.upsertNote(exportedNote.toEntity())
        return exportedNote
    }

    // --- Full Workspace JSON Backup & Restore ---

    suspend fun isDatabaseEmptyOnce(): Boolean {
        return noteDao.getAllNotesOnce().isEmpty() &&
            taskDao.getAllTasksOnce().isEmpty() &&
            mindMapDao.getAllBoardsOnce().isEmpty() &&
            noteTemplateDao.getAllTemplatesOnce().isEmpty()
    }

    suspend fun buildFullBackupSnapshot(preferences: UserPreferencesSnapshot): WorkspaceBackupData {
        val notes = noteDao.getAllNotesOnce().map { it.toDomain() }
        val tasks = taskDao.getAllTasksOnce().map { it.toDomain() }
        val boards = mindMapDao.getAllBoardsOnce().map { it.toDomain() }
        val templates = noteTemplateDao.getAllTemplatesOnce().map { it.toDomain() }
        return WorkspaceBackupData(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            preferences = preferences,
            notes = notes,
            tasks = tasks,
            mindMapBoards = boards,
            customTemplates = templates
        )
    }

    suspend fun restoreBackup(backup: WorkspaceBackupData, mode: BackupRestoreMode) {
        when (mode) {
            BackupRestoreMode.REPLACE -> {
                noteDao.deleteAllNotes()
                taskDao.deleteAllTasks()
                mindMapDao.deleteAllBoards()
                noteTemplateDao.deleteAllTemplates()

                if (backup.notes.isNotEmpty()) {
                    noteDao.upsertNotes(backup.notes.map { it.toEntity() })
                }
                if (backup.tasks.isNotEmpty()) {
                    taskDao.upsertTasks(backup.tasks.map { it.toEntity() })
                }
                if (backup.mindMapBoards.isNotEmpty()) {
                    mindMapDao.upsertBoards(backup.mindMapBoards.map { it.toEntity() })
                }
                if (backup.customTemplates.isNotEmpty()) {
                    noteTemplateDao.upsertTemplates(backup.customTemplates.map { it.toEntity() })
                }
            }

            BackupRestoreMode.MERGE -> {
                // Keep newer versions on ID collision and add all non-conflicting records
                val existingNotesById = noteDao.getAllNotesOnce().associateBy { it.id }
                val mergedNotes = backup.notes.filter { incoming ->
                    val current = existingNotesById[incoming.id]
                    current == null || incoming.updatedAt >= current.updatedAt
                }
                if (mergedNotes.isNotEmpty()) {
                    noteDao.upsertNotes(mergedNotes.map { it.toEntity() })
                }

                val existingTasksById = taskDao.getAllTasksOnce().associateBy { it.id }
                val mergedTasks = backup.tasks.filter { incoming ->
                    val current = existingTasksById[incoming.id]
                    current == null || incoming.updatedAt >= current.updatedAt
                }
                if (mergedTasks.isNotEmpty()) {
                    taskDao.upsertTasks(mergedTasks.map { it.toEntity() })
                }

                val existingBoardsById = mindMapDao.getAllBoardsOnce().associateBy { it.id }
                val mergedBoards = backup.mindMapBoards.filter { incoming ->
                    val current = existingBoardsById[incoming.id]
                    current == null || incoming.updatedAt >= current.updatedAt
                }
                if (mergedBoards.isNotEmpty()) {
                    mindMapDao.upsertBoards(mergedBoards.map { it.toEntity() })
                }

                val existingTemplatesById = noteTemplateDao.getAllTemplatesOnce().associateBy { it.id }
                val mergedTemplates = backup.customTemplates.filter { incoming ->
                    val current = existingTemplatesById[incoming.id]
                    current == null || incoming.createdAt >= current.createdAt
                }
                if (mergedTemplates.isNotEmpty()) {
                    noteTemplateDao.upsertTemplates(mergedTemplates.map { it.toEntity() })
                }
            }
        }
    }
}

