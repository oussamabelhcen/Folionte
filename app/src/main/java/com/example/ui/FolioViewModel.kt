package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.AutoBackupManager
import com.example.data.model.AutoBackupFileInfo
import com.example.data.model.AutoBackupState
import com.example.data.model.BacklinkTargetType
import com.example.data.model.BackupParseResult
import com.example.data.model.BackupRestoreMode
import com.example.data.model.BranchColor
import com.example.data.model.CalendarEntry
import com.example.data.model.CalendarViewMode
import com.example.data.model.ChecklistItem
import com.example.data.model.FocusPhase
import com.example.data.model.FocusTimerState
import com.example.data.model.MindMapBoard
import com.example.data.model.MindMapLayoutDirection
import com.example.data.model.MindMapNode
import com.example.data.model.NoteBacklink
import com.example.data.model.NoteRecord
import com.example.data.model.NoteTemplate
import com.example.data.model.PendingAutoRestore
import com.example.data.model.TaskFilter
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecord
import com.example.data.model.WorkspaceBackupData
import com.example.data.model.WorkspaceSection
import com.example.data.repository.FolioRepository
import com.example.data.repository.ThemePreferencesRepository
import com.example.ui.brainstorming.MindMapLayoutEngine
import com.example.ui.components.QuickCaptureMode
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.stringsForLanguage
import com.example.util.CalendarDate
import com.example.util.VoiceInputLanguage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class FolioUiState(
    val activeSection: WorkspaceSection = WorkspaceSection.DASHBOARD,
    val isDarkMode: Boolean? = null,
    val language: AppLanguage = AppLanguage.EN,
    val voiceInputLanguage: VoiceInputLanguage = VoiceInputLanguage.EN_US,
    val isAppLockEnabled: Boolean = false,
    val autoBackup: AutoBackupState = AutoBackupState(),
    val pendingAutoRestore: PendingAutoRestore? = null,
    val allNotes: List<NoteRecord> = emptyList(),
    val allNoteTemplates: List<NoteTemplate> = FolioRepository.BUILT_IN_TEMPLATES,
    val allTasks: List<TaskRecord> = emptyList(),
    val mindMapBoards: List<MindMapBoard> = emptyList(),
    val activeMindMapBoardId: String? = null,
    val selectedMindMapNodeId: String? = null,
    val editingMindMapNodeId: String? = null,
    val searchQuery: String = "",
    val selectedFolder: String? = null,
    val showArchivedNotes: Boolean = false,
    val taskFilter: TaskFilter = TaskFilter.ALL,
    val calendarViewMode: CalendarViewMode = CalendarViewMode.MONTH,
    val selectedDate: CalendarDate = CalendarDate.today(),
    val focusedMonth: CalendarDate = CalendarDate.today().firstDayOfMonth(),
    val editingNote: NoteRecord? = null,
    val editingTask: TaskRecord? = null,
    val quickAddDate: CalendarDate? = null,
    val quickCaptureMode: QuickCaptureMode? = null,
    val focusTimer: FocusTimerState = FocusTimerState(),
    val isSettingsOpen: Boolean = false,
    val statusBannerMessage: String? = null
) {
    val activeMindMapBoard: MindMapBoard?
        get() = mindMapBoards.find { it.id == activeMindMapBoardId } ?: mindMapBoards.firstOrNull()

    val availableFolders: List<String>
        get() = (listOf("Personal", "Work", "Ideas") + allNotes.map { it.folder })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    val filteredNotes: List<NoteRecord>
        get() {
            val query = searchQuery.trim().lowercase()
            return allNotes.filter { note ->
                val archiveMatch = note.isArchived == showArchivedNotes
                val folderMatch = selectedFolder == null || note.folder.equals(selectedFolder, ignoreCase = true)
                val queryMatch = query.isEmpty() ||
                    note.title.lowercase().contains(query) ||
                    note.content.lowercase().contains(query) ||
                    note.folder.lowercase().contains(query) ||
                    note.tags.any { it.lowercase().contains(query) } ||
                    note.checklist.any { it.text.lowercase().contains(query) }
                archiveMatch && folderMatch && queryMatch
            }
        }

    val pinnedNotes: List<NoteRecord>
        get() = filteredNotes.filter { it.isPinned && !it.isArchived }

    val unpinnedNotes: List<NoteRecord>
        get() = filteredNotes.filter { !it.isPinned || it.isArchived }

    val filteredTasks: List<TaskRecord>
        get() {
            val todayEpoch = CalendarDate.today().toEpochDay()
            val base = when (taskFilter) {
                TaskFilter.ALL -> allTasks
                TaskFilter.TODAY -> allTasks.filter { !it.isCompleted && it.dueDateEpochDay == todayEpoch }
                TaskFilter.UPCOMING -> allTasks.filter {
                    !it.isCompleted && it.dueDateEpochDay != null && it.dueDateEpochDay > todayEpoch
                }
                TaskFilter.COMPLETED -> allTasks.filter { it.isCompleted }
            }
            return base.sortedWith(
                compareBy<TaskRecord> { it.isCompleted }
                    .thenBy { it.dueDateEpochDay ?: Long.MAX_VALUE }
                    .thenBy { it.priority.sortRank }
                    .thenByDescending { it.updatedAt }
            )
        }

    val calendarEntriesByDay: Map<Long, List<CalendarEntry>>
        get() {
            val map = mutableMapOf<Long, MutableList<CalendarEntry>>()
            allTasks.forEach { task ->
                val day = task.dueDateEpochDay ?: return@forEach
                map.getOrPut(day) { mutableListOf() }.add(CalendarEntry.TaskEntry(task))
            }
            allNotes.filter { !it.isArchived && it.dueDateEpochDay != null }.forEach { note ->
                val day = note.dueDateEpochDay ?: return@forEach
                map.getOrPut(day) { mutableListOf() }.add(CalendarEntry.NoteEntry(note))
            }
            return map.mapValues { (_, entries) ->
                entries.sortedWith(
                    compareBy<CalendarEntry> { it.timeMinutes ?: Int.MAX_VALUE }
                        .thenBy { it is CalendarEntry.NoteEntry }
                )
            }
        }

    val activeTaskCount: Int get() = allTasks.count { !it.isCompleted }
    val activeNoteCount: Int get() = allNotes.count { !it.isArchived }
}

private data class LocalNavState(
    val activeSection: WorkspaceSection = WorkspaceSection.DASHBOARD,
    val activeMindMapBoardId: String? = null,
    val selectedMindMapNodeId: String? = null,
    val editingMindMapNodeId: String? = null,
    val searchQuery: String = "",
    val selectedFolder: String? = null,
    val showArchivedNotes: Boolean = false,
    val taskFilter: TaskFilter = TaskFilter.ALL,
    val calendarViewMode: CalendarViewMode = CalendarViewMode.MONTH,
    val selectedDate: CalendarDate = CalendarDate.today(),
    val focusedMonth: CalendarDate = CalendarDate.today().firstDayOfMonth(),
    val editingNote: NoteRecord? = null,
    val editingTask: TaskRecord? = null,
    val quickAddDate: CalendarDate? = null,
    val quickCaptureMode: QuickCaptureMode? = null,
    val focusTimer: FocusTimerState = FocusTimerState(),
    val isSettingsOpen: Boolean = false,
    val statusBannerMessage: String? = null,
    val isAutoBackupWorking: Boolean = false,
    val pendingAutoRestore: PendingAutoRestore? = null
)

class FolioViewModel(
    private val appContext: Context,
    private val repository: FolioRepository,
    private val themePreferences: ThemePreferencesRepository
) : ViewModel() {

    private val navState = MutableStateFlow(LocalNavState())
    private val optimisticBoards = MutableStateFlow<Map<String, MindMapBoard>>(emptyMap())
    private val mindMapWriteMutex = Mutex()
    private var initialBoardSeeded = false
    private var focusTickerJob: Job? = null
    private var debouncedBackupJob: Job? = null

    init {
        viewModelScope.launch {
            themePreferences.preferencesSnapshot.collect { prefs ->
                navState.update { current ->
                    val timer = current.focusTimer
                    val durationsChanged = timer.workMinutes != prefs.focusWorkMinutes ||
                        timer.breakMinutes != prefs.focusBreakMinutes
                    if (!durationsChanged) {
                        current
                    } else {
                        val updatedRemaining = if (!timer.isRunning && !timer.isActiveSession) {
                            (if (timer.phase == FocusPhase.WORK) prefs.focusWorkMinutes else prefs.focusBreakMinutes) * 60
                        } else {
                            timer.remainingSeconds
                        }
                        current.copy(
                            focusTimer = timer.copy(
                                workMinutes = prefs.focusWorkMinutes,
                                breakMinutes = prefs.focusBreakMinutes,
                                remainingSeconds = updatedRemaining
                            )
                        )
                    }
                }
            }
        }

        // Observe all workspace tables + preferences and schedule debounced automatic SAF backups
        viewModelScope.launch {
            combine(
                repository.allNotes,
                repository.allTasks,
                repository.allMindMapBoards,
                repository.customNoteTemplates,
                themePreferences.preferencesSnapshot
            ) { notes, tasks, boards, templates, prefs ->
                listOf(notes, tasks, boards, templates, prefs)
            }
                .drop(1)
                .collect {
                    scheduleDebouncedAutoBackup()
                }
        }
    }

    private fun scheduleDebouncedAutoBackup() {
        debouncedBackupJob?.cancel()
        debouncedBackupJob = viewModelScope.launch {
            delay(AUTO_BACKUP_DEBOUNCE_MS)
            AutoBackupManager.backupIfConfigured(
                context = appContext,
                repository = repository,
                preferences = themePreferences
            )
        }
    }

    private val notesAndTemplates = combine(
        repository.allNotes,
        repository.customNoteTemplates
    ) { notes, customTemplates ->
        notes to (FolioRepository.BUILT_IN_TEMPLATES + customTemplates)
    }

    private data class PrefsBundle(
        val prefs: com.example.data.model.UserPreferencesSnapshot,
        val voiceLanguage: VoiceInputLanguage,
        val appLockEnabled: Boolean,
        val autoBackup: AutoBackupState
    )

    private val prefsBundle = combine(
        themePreferences.preferencesSnapshot,
        themePreferences.voiceInputLanguage,
        themePreferences.appLockEnabled,
        themePreferences.autoBackupState
    ) { prefs, voiceLang, appLockEnabled, autoBackup ->
        PrefsBundle(prefs, voiceLang, appLockEnabled, autoBackup)
    }

    private val mergedMindMapBoards = combine(
        repository.allMindMapBoards,
        optimisticBoards
    ) { dbBoards, pendingMap ->
        if (pendingMap.isEmpty()) {
            dbBoards
        } else {
            val dbIds = dbBoards.map { it.id }.toSet()
            val updatedDbBoards = dbBoards.map { board ->
                pendingMap[board.id] ?: board
            }
            val newlyCreated = pendingMap.values
                .filter { it.id !in dbIds }
                .sortedByDescending { it.updatedAt }
            newlyCreated + updatedDbBoards
        }
    }

    val uiState: StateFlow<FolioUiState> = combine(
        notesAndTemplates,
        repository.allTasks,
        mergedMindMapBoards,
        prefsBundle,
        navState
    ) { (notes, templates), tasks, boards, bundle, local ->
        val prefs = bundle.prefs
        val liveLinkedTask = local.focusTimer.linkedTaskId?.let { id -> tasks.find { it.id == id } }
        val syncedFocusTimer = if (liveLinkedTask != null) {
            local.focusTimer.copy(
                linkedTaskTitle = liveLinkedTask.title,
                linkedTaskCompleted = liveLinkedTask.isCompleted
            )
        } else {
            local.focusTimer
        }
        FolioUiState(
            activeSection = local.activeSection,
            isDarkMode = prefs.isDarkMode,
            language = AppLanguage.fromCode(prefs.languageCode),
            voiceInputLanguage = bundle.voiceLanguage,
            isAppLockEnabled = bundle.appLockEnabled,
            autoBackup = bundle.autoBackup.copy(isWorking = local.isAutoBackupWorking),
            pendingAutoRestore = local.pendingAutoRestore,
            allNotes = notes,
            allNoteTemplates = templates,
            allTasks = tasks,
            mindMapBoards = boards,
            activeMindMapBoardId = local.activeMindMapBoardId,
            selectedMindMapNodeId = local.selectedMindMapNodeId,
            editingMindMapNodeId = local.editingMindMapNodeId,
            searchQuery = local.searchQuery,
            selectedFolder = local.selectedFolder,
            showArchivedNotes = local.showArchivedNotes,
            taskFilter = local.taskFilter,
            calendarViewMode = local.calendarViewMode,
            selectedDate = local.selectedDate,
            focusedMonth = local.focusedMonth,
            editingNote = local.editingNote,
            editingTask = local.editingTask,
            quickAddDate = local.quickAddDate,
            quickCaptureMode = local.quickCaptureMode,
            focusTimer = syncedFocusTimer,
            isSettingsOpen = local.isSettingsOpen,
            statusBannerMessage = local.statusBannerMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FolioUiState()
    )

    fun selectSection(section: WorkspaceSection) {
        navState.update { it.copy(activeSection = section) }
    }

    fun toggleDarkMode(currentlyDark: Boolean) {
        viewModelScope.launch {
            themePreferences.setDarkMode(!currentlyDark)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            themePreferences.setLanguage(language)
        }
    }

    fun setVoiceInputLanguage(voiceLanguage: VoiceInputLanguage) {
        viewModelScope.launch {
            themePreferences.setVoiceInputLanguage(voiceLanguage)
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themePreferences.setAppLockEnabled(enabled)
        }
    }

    // --- Automatic SAF Folder Backup & Restore ---

    fun dismissFirstLaunchBackupPrompt() {
        viewModelScope.launch {
            themePreferences.markAutoBackupPrompted()
        }
    }

    fun onAutoBackupFolderSelected(treeUri: Uri, openRestoreIfFound: Boolean = false) {
        viewModelScope.launch {
            navState.update { it.copy(isAutoBackupWorking = true) }
            try {
                val previousUri = themePreferences.getAutoBackupFolderUriOnce()
                val permissionResult = AutoBackupManager.takePersistableFolderPermission(
                    context = appContext,
                    newTreeUri = treeUri,
                    previousTreeUriString = previousUri
                )
                if (permissionResult.isFailure) {
                    val err = permissionResult.exceptionOrNull()?.message
                        ?: "Could not grant folder permission"
                    themePreferences.recordAutoBackupError(err)
                    navState.update { it.copy(statusBannerMessage = err) }
                    return@launch
                }

                val displayName = permissionResult.getOrThrow()
                themePreferences.setAutoBackupFolder(treeUri.toString(), displayName)

                val isDbEmpty = repository.isDatabaseEmptyOnce()
                val scan = AutoBackupManager.scanFolderForBackups(appContext, treeUri)
                val strings = stringsForLanguage(uiState.value.language)

                when {
                    isDbEmpty && scan.latestValidBackup != null -> {
                        navState.update {
                            it.copy(
                                pendingAutoRestore = PendingAutoRestore(
                                    backup = scan.latestValidBackup,
                                    fileName = scan.latestValidFileName ?: "backup.json",
                                    availableFiles = scan.files,
                                    isFreshInstallPrompt = true
                                )
                            )
                        }
                    }
                    openRestoreIfFound && scan.latestValidBackup != null -> {
                        navState.update {
                            it.copy(
                                pendingAutoRestore = PendingAutoRestore(
                                    backup = scan.latestValidBackup,
                                    fileName = scan.latestValidFileName ?: "backup.json",
                                    availableFiles = scan.files,
                                    isFreshInstallPrompt = false
                                )
                            )
                        }
                    }
                    openRestoreIfFound -> {
                        navState.update {
                            it.copy(statusBannerMessage = scan.errorMessage ?: strings.autoBackupNoFilesFound)
                        }
                    }
                    !isDbEmpty -> {
                        AutoBackupManager.backupIfConfigured(
                            context = appContext,
                            repository = repository,
                            preferences = themePreferences,
                            forceWrite = true
                        )
                        navState.update { it.copy(statusBannerMessage = strings.autoBackupFolderUpdated) }
                    }
                    else -> {
                        navState.update { it.copy(statusBannerMessage = strings.autoBackupFolderUpdated) }
                    }
                }
            } finally {
                navState.update { it.copy(isAutoBackupWorking = false) }
            }
        }
    }

    fun requestRestoreFromAutoBackupFolder() {
        viewModelScope.launch {
            val folderUriStr = themePreferences.getAutoBackupFolderUriOnce() ?: return@launch
            val treeUri = runCatching { Uri.parse(folderUriStr) }.getOrNull() ?: return@launch
            val strings = stringsForLanguage(uiState.value.language)
            navState.update { it.copy(isAutoBackupWorking = true) }
            try {
                if (!AutoBackupManager.hasPersistedFolderPermission(appContext, treeUri)) {
                    val msg = "Backup folder access was revoked. Please choose a folder again."
                    themePreferences.recordAutoBackupError(msg)
                    navState.update { it.copy(statusBannerMessage = msg) }
                    return@launch
                }
                val scan = AutoBackupManager.scanFolderForBackups(appContext, treeUri)
                if (scan.latestValidBackup != null) {
                    val isDbEmpty = repository.isDatabaseEmptyOnce()
                    navState.update {
                        it.copy(
                            pendingAutoRestore = PendingAutoRestore(
                                backup = scan.latestValidBackup,
                                fileName = scan.latestValidFileName ?: "backup.json",
                                availableFiles = scan.files,
                                isFreshInstallPrompt = isDbEmpty
                            )
                        )
                    }
                } else {
                    navState.update {
                        it.copy(statusBannerMessage = scan.errorMessage ?: strings.autoBackupNoFilesFound)
                    }
                }
            } finally {
                navState.update { it.copy(isAutoBackupWorking = false) }
            }
        }
    }

    fun selectAutoRestoreFile(file: AutoBackupFileInfo) {
        val current = navState.value.pendingAutoRestore ?: return
        viewModelScope.launch {
            navState.update { it.copy(isAutoBackupWorking = true) }
            try {
                val uri = runCatching { Uri.parse(file.uriString) }.getOrNull() ?: return@launch
                when (val parsed = AutoBackupManager.readAndParseBackupFile(appContext, uri)) {
                    is BackupParseResult.Success -> {
                        navState.update {
                            it.copy(
                                pendingAutoRestore = current.copy(
                                    backup = parsed.data,
                                    fileName = file.displayName
                                )
                            )
                        }
                    }
                    is BackupParseResult.Error -> {
                        navState.update { it.copy(statusBannerMessage = parsed.message) }
                    }
                }
            } finally {
                navState.update { it.copy(isAutoBackupWorking = false) }
            }
        }
    }

    fun dismissPendingAutoRestore() {
        navState.update { it.copy(pendingAutoRestore = null) }
    }

    // --- Notes actions ---

    fun updateSearchQuery(query: String) {
        navState.update { it.copy(searchQuery = query) }
    }

    fun selectFolder(folder: String?) {
        navState.update { it.copy(selectedFolder = folder) }
    }

    fun toggleShowArchived() {
        navState.update { it.copy(showArchivedNotes = !it.showArchivedNotes) }
    }

    fun openNewNote(startWithChecklist: Boolean = false) {
        val currentFolder = navState.value.selectedFolder ?: "Personal"
        val draft = NoteRecord(
            folder = currentFolder,
            checklist = if (startWithChecklist) listOf(com.example.data.model.ChecklistItem(text = "")) else emptyList()
        )
        navState.update { it.copy(editingNote = draft) }
    }

    fun openNoteEditor(note: NoteRecord) {
        navState.update { it.copy(editingNote = note) }
    }

    fun openSourceNoteById(noteId: String) {
        val found = uiState.value.allNotes.find { it.id == noteId } ?: return
        navState.update {
            it.copy(
                activeSection = WorkspaceSection.NOTES,
                showArchivedNotes = found.isArchived,
                editingNote = found
            )
        }
    }

    fun updateEditingNoteDraft(draft: NoteRecord) {
        navState.update { current ->
            if (current.editingNote?.id == draft.id) {
                current.copy(editingNote = draft)
            } else {
                current
            }
        }
    }

    fun closeNoteEditor() {
        navState.update { it.copy(editingNote = null) }
    }

    fun saveNote(note: NoteRecord) {
        val hasAnyContent = note.title.isNotBlank() ||
            note.content.isNotBlank() ||
            note.checklist.any { it.text.isNotBlank() } ||
            note.backlinks.isNotEmpty() ||
            note.dueDateEpochDay != null
        viewModelScope.launch {
            if (hasAnyContent) {
                repository.saveNote(note)
            }
            navState.update {
                if (it.editingNote?.id == note.id) it.copy(editingNote = null) else it
            }
        }
    }

    // --- Stage 3: Quick Capture, Note Templates & Internal Backlinks ---

    fun openQuickCapture(mode: QuickCaptureMode = QuickCaptureMode.TASK) {
        navState.update { it.copy(quickCaptureMode = mode) }
    }

    fun closeQuickCapture() {
        navState.update { it.copy(quickCaptureMode = null) }
    }

    fun quickCaptureNote(note: NoteRecord) {
        val hasAnyContent = note.title.isNotBlank() ||
            note.content.isNotBlank() ||
            note.checklist.any { it.text.isNotBlank() }
        if (!hasAnyContent) return
        viewModelScope.launch {
            repository.saveNote(note)
            navState.update {
                it.copy(
                    quickCaptureMode = null,
                    statusBannerMessage = "Saved note to ${note.folder}"
                )
            }
        }
    }

    fun quickCaptureTask(task: TaskRecord) {
        if (task.title.isBlank()) return
        viewModelScope.launch {
            repository.saveTask(task)
            navState.update {
                it.copy(
                    quickCaptureMode = null,
                    statusBannerMessage = "Added task \"${task.title}\""
                )
            }
        }
    }

    fun openNewNoteFromTemplate(template: NoteTemplate) {
        val draft = NoteRecord(
            title = template.title,
            content = template.content,
            folder = template.folder,
            tags = template.tags,
            color = template.color,
            checklist = template.checklistItems.map { ChecklistItem(text = it) }
        )
        navState.update { it.copy(editingNote = draft) }
    }

    fun saveNoteAsTemplate(name: String, note: NoteRecord) {
        val cleanName = name.trim().ifBlank { "Custom Template" }
        val template = NoteTemplate(
            name = cleanName,
            description = note.folder,
            title = note.title.ifBlank { cleanName },
            content = note.content,
            folder = note.folder,
            tags = note.tags,
            color = note.color,
            checklistItems = note.checklist.map { it.text }.filter { it.isNotBlank() },
            isBuiltIn = false
        )
        viewModelScope.launch {
            repository.saveCustomTemplate(template)
            navState.update { it.copy(statusBannerMessage = "Saved template \"$cleanName\"") }
        }
    }

    fun deleteCustomTemplate(templateId: String) {
        viewModelScope.launch {
            repository.deleteCustomTemplate(templateId)
            navState.update { it.copy(statusBannerMessage = "Template deleted") }
        }
    }

    fun openBacklink(backlink: NoteBacklink) {
        when (backlink.targetType) {
            BacklinkTargetType.NOTE -> {
                val found = uiState.value.allNotes.find { it.id == backlink.targetId }
                if (found != null) {
                    navState.update {
                        it.copy(
                            activeSection = WorkspaceSection.NOTES,
                            showArchivedNotes = found.isArchived,
                            editingNote = found
                        )
                    }
                } else {
                    navState.update { it.copy(statusBannerMessage = "Linked note is no longer available") }
                }
            }
            BacklinkTargetType.MIND_MAP -> {
                val found = uiState.value.mindMapBoards.find { it.id == backlink.targetId }
                if (found != null) {
                    navState.update {
                        it.copy(
                            editingNote = null,
                            activeSection = WorkspaceSection.BRAINSTORMING,
                            activeMindMapBoardId = found.id,
                            selectedMindMapNodeId = null,
                            editingMindMapNodeId = null
                        )
                    }
                } else {
                    navState.update { it.copy(statusBannerMessage = "Linked mind map is no longer available") }
                }
            }
        }
    }

    fun openMindMapBoardFromDashboard(boardId: String) {
        navState.update {
            it.copy(
                activeSection = WorkspaceSection.BRAINSTORMING,
                activeMindMapBoardId = boardId,
                selectedMindMapNodeId = null,
                editingMindMapNodeId = null
            )
        }
    }

    fun createMindMapBoardAndOpen() {
        val nextNumber = uiState.value.mindMapBoards.size + 1
        createMindMapBoard("Mind Map $nextNumber")
        navState.update { it.copy(activeSection = WorkspaceSection.BRAINSTORMING) }
    }

    fun convertChecklistItemToTask(
        note: NoteRecord,
        itemId: String,
        dueDateEpochDay: Long?,
        dueTimeMinutes: Int?,
        priority: TaskPriority
    ) {
        viewModelScope.launch {
            val updated = repository.convertChecklistItemToTask(
                note = note,
                itemId = itemId,
                dueDateEpochDay = dueDateEpochDay,
                dueTimeMinutes = dueTimeMinutes,
                priority = priority
            )
            navState.update {
                it.copy(
                    editingNote = updated,
                    statusBannerMessage = "Synced to Tasks & Calendar"
                )
            }
        }
    }

    fun toggleNotePin(noteId: String) {
        viewModelScope.launch { repository.toggleNotePin(noteId) }
    }

    fun toggleNoteArchive(noteId: String) {
        viewModelScope.launch { repository.toggleNoteArchive(noteId) }
    }

    fun toggleChecklistItemOnCard(noteId: String, itemId: String) {
        viewModelScope.launch { repository.toggleChecklistItemOnCard(noteId, itemId) }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
            navState.update {
                if (it.editingNote?.id == noteId) it.copy(editingNote = null) else it
            }
        }
    }

    // --- Tasks actions ---

    fun selectTaskFilter(filter: TaskFilter) {
        navState.update { it.copy(taskFilter = filter) }
    }

    fun openNewTask(prefillDate: CalendarDate? = null) {
        val draft = TaskRecord(
            dueDateEpochDay = prefillDate?.toEpochDay()
        )
        navState.update { it.copy(editingTask = draft, quickAddDate = null) }
    }

    fun openTaskEditor(task: TaskRecord) {
        navState.update { it.copy(editingTask = task, quickAddDate = null) }
    }

    fun updateEditingTaskDraft(draft: TaskRecord) {
        navState.update { current ->
            if (current.editingTask?.id == draft.id) {
                current.copy(editingTask = draft)
            } else {
                current
            }
        }
    }

    fun closeTaskEditor() {
        navState.update { it.copy(editingTask = null) }
    }

    fun saveTask(task: TaskRecord) {
        if (task.title.isBlank()) {
            closeTaskEditor()
            return
        }
        viewModelScope.launch {
            repository.saveTask(task)
            navState.update { it.copy(editingTask = null, quickAddDate = null) }
        }
    }

    fun toggleTaskCompletion(taskId: String) {
        viewModelScope.launch { repository.toggleTaskCompletion(taskId) }
    }

    fun toggleSubtask(taskId: String, subtaskId: String) {
        viewModelScope.launch { repository.toggleSubtask(taskId, subtaskId) }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            navState.update {
                if (it.editingTask?.id == taskId) it.copy(editingTask = null) else it
            }
        }
    }

    // --- Calendar actions ---

    fun selectCalendarViewMode(mode: CalendarViewMode) {
        navState.update { it.copy(calendarViewMode = mode) }
    }

    fun selectCalendarDate(date: CalendarDate, openQuickAdd: Boolean = false) {
        navState.update {
            it.copy(
                selectedDate = date,
                focusedMonth = date.firstDayOfMonth(),
                quickAddDate = if (openQuickAdd) date else it.quickAddDate
            )
        }
    }

    fun openQuickAddForDate(date: CalendarDate) {
        navState.update {
            it.copy(
                selectedDate = date,
                focusedMonth = date.firstDayOfMonth(),
                quickAddDate = date
            )
        }
    }

    fun closeQuickAdd() {
        navState.update { it.copy(quickAddDate = null) }
    }

    fun navigateCalendarStep(direction: Int) {
        navState.update { current ->
            when (current.calendarViewMode) {
                CalendarViewMode.MONTH -> {
                    val nextMonth = current.focusedMonth.plusMonths(direction)
                    current.copy(focusedMonth = nextMonth)
                }
                CalendarViewMode.WEEK -> {
                    val nextDate = current.selectedDate.plusDays(direction * 7L)
                    current.copy(selectedDate = nextDate, focusedMonth = nextDate.firstDayOfMonth())
                }
                CalendarViewMode.DAY -> {
                    val nextDate = current.selectedDate.plusDays(direction.toLong())
                    current.copy(selectedDate = nextDate, focusedMonth = nextDate.firstDayOfMonth())
                }
            }
        }
    }

    fun jumpCalendarToToday() {
        val today = CalendarDate.today()
        navState.update {
            it.copy(
                selectedDate = today,
                focusedMonth = today.firstDayOfMonth()
            )
        }
    }

    // --- Mind Map Studio (Stage 2) actions ---

    private fun currentActiveMindMapBoard(): MindMapBoard? {
        val activeId = navState.value.activeMindMapBoardId
        val pending = optimisticBoards.value
        if (activeId != null && pending.containsKey(activeId)) {
            return pending[activeId]
        }
        val fromUi = uiState.value.activeMindMapBoard
        if (fromUi != null) {
            return pending[fromUi.id] ?: fromUi
        }
        return pending.values.firstOrNull()
    }

    private fun commitMindMapMutation(
        updatedBoard: MindMapBoard,
        updateNav: (LocalNavState) -> LocalNavState = { it }
    ) {
        val stampedBoard = updatedBoard.copy(updatedAt = System.currentTimeMillis())
        optimisticBoards.update { it + (stampedBoard.id to stampedBoard) }
        navState.update(updateNav)
        viewModelScope.launch {
            mindMapWriteMutex.withLock {
                repository.saveMindMapBoard(stampedBoard)
            }
            optimisticBoards.update { current ->
                if (current[stampedBoard.id] === stampedBoard) {
                    current - stampedBoard.id
                } else {
                    current
                }
            }
        }
    }

    fun ensureInitialMindMapBoard() {
        if (initialBoardSeeded || uiState.value.mindMapBoards.isNotEmpty() || optimisticBoards.value.isNotEmpty()) return
        initialBoardSeeded = true
        createMindMapBoard("Main Mind Map")
    }

    fun selectMindMapBoard(boardId: String) {
        val board = optimisticBoards.value[boardId] ?: uiState.value.mindMapBoards.find { it.id == boardId }
        val rootId = board?.nodes?.firstOrNull { it.parentId == null }?.id ?: board?.nodes?.firstOrNull()?.id
        navState.update {
            it.copy(
                activeMindMapBoardId = boardId,
                selectedMindMapNodeId = rootId,
                editingMindMapNodeId = null
            )
        }
    }

    fun createMindMapBoard(title: String) {
        val cleanTitle = title.trim().ifBlank { "Untitled Mind Map" }
        val rootNode = MindMapNode(
            id = UUID.randomUUID().toString(),
            parentId = null,
            text = cleanTitle,
            color = BranchColor.INDIGO,
            x = 0f,
            y = 0f,
            orderIndex = 0
        )
        val board = MindMapBoard(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            layoutDirection = MindMapLayoutDirection.LEFT_TO_RIGHT,
            isAutoLayout = true,
            nodes = listOf(rootNode)
        )
        commitMindMapMutation(board) {
            it.copy(
                activeMindMapBoardId = board.id,
                selectedMindMapNodeId = rootNode.id,
                editingMindMapNodeId = null
            )
        }
    }

    fun renameMindMapBoard(boardId: String, newTitle: String) {
        val board = optimisticBoards.value[boardId] ?: uiState.value.mindMapBoards.find { it.id == boardId } ?: return
        val cleaned = newTitle.trim().ifBlank { return }
        commitMindMapMutation(board.copy(title = cleaned))
    }

    fun duplicateMindMapBoard(boardId: String) {
        viewModelScope.launch {
            val copy = mindMapWriteMutex.withLock {
                repository.duplicateMindMapBoard(boardId)
            }
            if (copy != null) {
                val rootId = copy.nodes.firstOrNull { it.parentId == null }?.id ?: copy.nodes.firstOrNull()?.id
                navState.update {
                    it.copy(
                        activeMindMapBoardId = copy.id,
                        selectedMindMapNodeId = rootId,
                        editingMindMapNodeId = null,
                        statusBannerMessage = "Duplicated as \"${copy.title}\""
                    )
                }
            }
        }
    }

    fun deleteMindMapBoard(boardId: String) {
        val remaining = uiState.value.mindMapBoards.filterNot { it.id == boardId }
        optimisticBoards.update { it - boardId }
        viewModelScope.launch {
            mindMapWriteMutex.withLock {
                repository.deleteMindMapBoard(boardId)
            }
            val nextBoard = remaining.firstOrNull()
            val nextRootId = nextBoard?.nodes?.firstOrNull { it.parentId == null }?.id
            navState.update {
                it.copy(
                    activeMindMapBoardId = nextBoard?.id,
                    selectedMindMapNodeId = nextRootId,
                    editingMindMapNodeId = null
                )
            }
        }
    }

    fun selectMindMapNode(nodeId: String?) {
        navState.update {
            it.copy(
                selectedMindMapNodeId = nodeId,
                editingMindMapNodeId = if (nodeId == it.editingMindMapNodeId) it.editingMindMapNodeId else null
            )
        }
    }

    fun startMindMapInlineEdit(nodeId: String) {
        navState.update {
            it.copy(
                selectedMindMapNodeId = nodeId,
                editingMindMapNodeId = nodeId
            )
        }
    }

    fun commitMindMapInlineEdit(nodeId: String, newText: String) {
        val board = currentActiveMindMapBoard() ?: return
        val cleaned = newText.trim().ifBlank { "Untitled Idea" }
        val updatedNodes = board.nodes.map { node ->
            if (node.id == nodeId) node.copy(text = cleaned) else node
        }
        commitMindMapMutation(board.copy(nodes = updatedNodes)) {
            it.copy(editingMindMapNodeId = null)
        }
    }

    fun addMindMapChild(requestedParentId: String? = null) {
        val board = currentActiveMindMapBoard() ?: return
        val rootNode = board.nodes.firstOrNull { it.parentId == null } ?: board.nodes.firstOrNull() ?: return
        val candidateId = requestedParentId ?: navState.value.selectedMindMapNodeId
        val parent = candidateId?.let { id -> board.nodes.find { it.id == id } } ?: rootNode
        val parentId = parent.id

        val existingSiblings = board.nodes.filter { it.parentId == parentId }
        val nextOrder = (existingSiblings.maxOfOrNull { it.orderIndex } ?: -1) + 1
        val branchColor = if (parent.parentId == null) {
            BranchColor.nextForBranchIndex(existingSiblings.size)
        } else {
            parent.color
        }

        val safeParentX = if (parent.x.isFinite()) parent.x else 0f
        val safeParentY = if (parent.y.isFinite()) parent.y else 0f
        val siblingIndex = existingSiblings.size
        val centeredSpread = siblingIndex - (siblingIndex / 2f)

        val childX: Float
        val childY: Float
        if (board.layoutDirection == MindMapLayoutDirection.TOP_TO_BOTTOM) {
            childX = safeParentX + (centeredSpread * 206f)
            childY = safeParentY + 136f
        } else {
            childX = safeParentX + 244f
            childY = safeParentY + (centeredSpread * 86f)
        }

        val newChild = MindMapNode(
            id = UUID.randomUUID().toString(),
            parentId = parentId,
            text = "New Idea",
            color = branchColor,
            x = if (childX.isFinite()) childX else 244f,
            y = if (childY.isFinite()) childY else 0f,
            isCollapsed = false,
            orderIndex = nextOrder
        )

        // Collect parent and all ancestors so any collapsed ancestor is automatically expanded
        val nodesById = board.nodes.associateBy { it.id }
        val ancestorIds = mutableSetOf<String>()
        var cursor: MindMapNode? = parent
        var guard = 0
        while (cursor != null && guard < board.nodes.size + 1) {
            ancestorIds.add(cursor.id)
            cursor = cursor.parentId?.let { nodesById[it] }
            guard++
        }

        val baseNodes = board.nodes.map { node ->
            val sanitized = if (!node.x.isFinite() || !node.y.isFinite()) {
                node.copy(
                    x = if (node.x.isFinite()) node.x else 0f,
                    y = if (node.y.isFinite()) node.y else 0f
                )
            } else {
                node
            }
            if (sanitized.id in ancestorIds && sanitized.isCollapsed) {
                sanitized.copy(isCollapsed = false)
            } else {
                sanitized
            }
        } + newChild

        val finalNodes = if (board.isAutoLayout) {
            MindMapLayoutEngine.applyTreeLayout(baseNodes, board.layoutDirection)
        } else {
            baseNodes
        }

        commitMindMapMutation(board.copy(nodes = finalNodes)) {
            it.copy(
                activeMindMapBoardId = board.id,
                selectedMindMapNodeId = newChild.id,
                editingMindMapNodeId = null
            )
        }
    }

    fun addMindMapSibling(nodeId: String) {
        val board = currentActiveMindMapBoard() ?: return
        val target = board.nodes.find { it.id == nodeId } ?: run {
            addMindMapChild(null)
            return
        }
        val parentId = target.parentId ?: run {
            addMindMapChild(nodeId)
            return
        }
        val parent = board.nodes.find { it.id == parentId } ?: run {
            addMindMapChild(null)
            return
        }
        val siblings = board.nodes.filter { it.parentId == parentId }.sortedBy { it.orderIndex }
        val insertOrder = target.orderIndex + 1

        val color = if (parent.parentId == null) {
            BranchColor.nextForBranchIndex(siblings.size)
        } else {
            target.color
        }

        val safeTargetX = if (target.x.isFinite()) target.x else 0f
        val safeTargetY = if (target.y.isFinite()) target.y else 0f
        val newSibling = MindMapNode(
            id = UUID.randomUUID().toString(),
            parentId = parentId,
            text = "New Idea",
            color = color,
            x = safeTargetX + if (board.layoutDirection == MindMapLayoutDirection.TOP_TO_BOTTOM) 206f else 0f,
            y = safeTargetY + if (board.layoutDirection == MindMapLayoutDirection.LEFT_TO_RIGHT) 86f else 0f,
            isCollapsed = false,
            orderIndex = insertOrder
        )

        val shiftedNodes = board.nodes.map { node ->
            when {
                node.id == parentId && node.isCollapsed -> node.copy(isCollapsed = false)
                node.parentId == parentId && node.orderIndex >= insertOrder -> node.copy(orderIndex = node.orderIndex + 1)
                else -> node
            }
        } + newSibling

        val finalNodes = if (board.isAutoLayout) {
            MindMapLayoutEngine.applyTreeLayout(shiftedNodes, board.layoutDirection)
        } else {
            shiftedNodes
        }

        commitMindMapMutation(board.copy(nodes = finalNodes)) {
            it.copy(
                activeMindMapBoardId = board.id,
                selectedMindMapNodeId = newSibling.id,
                editingMindMapNodeId = null
            )
        }
    }

    fun changeMindMapNodeColor(nodeId: String, color: BranchColor) {
        val board = currentActiveMindMapBoard() ?: return
        val target = board.nodes.find { it.id == nodeId } ?: return
        val subtreeIds = MindMapLayoutEngine.collectSubtreeIds(nodeId, board.nodes)
        val updatedNodes = board.nodes.map { node ->
            when {
                node.id == nodeId -> node.copy(color = color)
                node.id in subtreeIds && node.color == target.color -> node.copy(color = color)
                else -> node
            }
        }
        commitMindMapMutation(board.copy(nodes = updatedNodes))
    }

    fun updateMindMapNodeStatus(nodeId: String, status: com.example.data.model.NodeStatus) {
        val board = currentActiveMindMapBoard() ?: return
        val updatedNodes = board.nodes.map { node ->
            if (node.id == nodeId) node.copy(status = status) else node
        }
        commitMindMapMutation(board.copy(nodes = updatedNodes))
    }

    fun updateMindMapNodeAttachments(
        nodeId: String,
        status: com.example.data.model.NodeStatus,
        linkUrl: String?,
        imageSource: String?
    ) {
        val board = currentActiveMindMapBoard() ?: return
        val updatedNodes = board.nodes.map { node ->
            if (node.id == nodeId) {
                node.copy(
                    status = status,
                    linkUrl = linkUrl,
                    imageSource = imageSource
                )
            } else {
                node
            }
        }
        commitMindMapMutation(board.copy(nodes = updatedNodes)) {
            it.copy(statusBannerMessage = "Node details updated")
        }
    }

    fun toggleMindMapNodeCollapse(nodeId: String) {
        val board = currentActiveMindMapBoard() ?: return
        val toggled = board.nodes.map { node ->
            if (node.id == nodeId) node.copy(isCollapsed = !node.isCollapsed) else node
        }
        val finalNodes = if (board.isAutoLayout) {
            MindMapLayoutEngine.applyTreeLayout(toggled, board.layoutDirection)
        } else {
            toggled
        }
        commitMindMapMutation(board.copy(nodes = finalNodes))
    }

    fun deleteMindMapNode(nodeId: String) {
        val board = currentActiveMindMapBoard() ?: return
        val target = board.nodes.find { it.id == nodeId } ?: return
        if (target.parentId == null) return // Never delete root node
        val removeIds = MindMapLayoutEngine.collectSubtreeIds(nodeId, board.nodes)
        val remaining = board.nodes.filterNot { it.id in removeIds }
        val finalNodes = if (board.isAutoLayout) {
            MindMapLayoutEngine.applyTreeLayout(remaining, board.layoutDirection)
        } else {
            remaining
        }
        commitMindMapMutation(board.copy(nodes = finalNodes)) {
            it.copy(
                selectedMindMapNodeId = target.parentId,
                editingMindMapNodeId = null
            )
        }
    }

    fun moveMindMapNode(nodeId: String, newX: Float, newY: Float) {
        val board = currentActiveMindMapBoard() ?: return
        val safeX = if (newX.isFinite()) newX else 0f
        val safeY = if (newY.isFinite()) newY else 0f
        val updatedNodes = board.nodes.map { node ->
            if (node.id == nodeId) node.copy(x = safeX, y = safeY) else node
        }
        commitMindMapMutation(
            board.copy(
                isAutoLayout = false,
                nodes = updatedNodes
            )
        )
    }

    fun toggleMindMapLayoutDirection() {
        val board = currentActiveMindMapBoard() ?: return
        val nextDirection = when (board.layoutDirection) {
            MindMapLayoutDirection.LEFT_TO_RIGHT -> MindMapLayoutDirection.TOP_TO_BOTTOM
            MindMapLayoutDirection.TOP_TO_BOTTOM -> MindMapLayoutDirection.LEFT_TO_RIGHT
        }
        val laidOut = MindMapLayoutEngine.applyTreeLayout(board.nodes, nextDirection)
        commitMindMapMutation(
            board.copy(
                layoutDirection = nextDirection,
                isAutoLayout = true,
                nodes = laidOut
            )
        )
    }

    fun runMindMapAutoLayout() {
        val board = currentActiveMindMapBoard() ?: return
        val laidOut = MindMapLayoutEngine.applyTreeLayout(board.nodes, board.layoutDirection)
        commitMindMapMutation(
            board.copy(
                isAutoLayout = true,
                nodes = laidOut
            )
        ) {
            it.copy(statusBannerMessage = "Auto-layout applied")
        }
    }

    fun convertMindMapNodeToTask(
        boardId: String,
        nodeId: String,
        title: String,
        dueDateEpochDay: Long?,
        dueTimeMinutes: Int?,
        priority: TaskPriority
    ) {
        viewModelScope.launch {
            val task = repository.convertMindMapNodeToTask(
                boardId = boardId,
                nodeId = nodeId,
                title = title,
                dueDateEpochDay = dueDateEpochDay,
                dueTimeMinutes = dueTimeMinutes,
                priority = priority
            )
            if (task != null) {
                navState.update {
                    it.copy(statusBannerMessage = "Added \"${task.title}\" to Tasks & Calendar")
                }
            }
        }
    }

    fun exportActiveMindMapAsNote() {
        val board = uiState.value.activeMindMapBoard ?: return
        viewModelScope.launch {
            val exportedNote = repository.exportMindMapAsNote(board)
            navState.update {
                it.copy(
                    statusBannerMessage = "Exported \"${exportedNote.title}\" to Notes"
                )
            }
        }
    }

    // --- Stage 4: Focus Mode (Pomodoro) & Settings / JSON Backup ---

    fun startFocusForTask(task: TaskRecord) {
        val current = navState.value.focusTimer
        if (current.linkedTaskId == task.id) {
            navState.update { it.copy(focusTimer = current.copy(isPanelExpanded = true)) }
            return
        }
        val workSecs = current.workMinutes.coerceAtLeast(1) * 60
        navState.update {
            it.copy(
                focusTimer = current.copy(
                    linkedTaskId = task.id,
                    linkedTaskTitle = task.title,
                    linkedTaskCompleted = task.isCompleted,
                    phase = FocusPhase.WORK,
                    remainingSeconds = workSecs,
                    isRunning = true,
                    isPanelExpanded = true
                )
            )
        }
        startFocusTicker()
    }

    fun toggleFocusPlayPause() {
        val current = navState.value.focusTimer
        val nextRunning = !current.isRunning
        val nextRemaining = if (nextRunning && current.remainingSeconds <= 0) {
            current.totalPhaseSeconds
        } else {
            current.remainingSeconds
        }
        navState.update {
            it.copy(
                focusTimer = current.copy(
                    isRunning = nextRunning,
                    remainingSeconds = nextRemaining
                )
            )
        }
        if (nextRunning) {
            startFocusTicker()
        } else {
            focusTickerJob?.cancel()
            focusTickerJob = null
        }
    }

    fun resetFocusTimer() {
        focusTickerJob?.cancel()
        focusTickerJob = null
        navState.update { current ->
            val timer = current.focusTimer
            current.copy(
                focusTimer = timer.copy(
                    remainingSeconds = timer.totalPhaseSeconds,
                    isRunning = false
                )
            )
        }
    }

    fun selectFocusPhase(phase: FocusPhase) {
        focusTickerJob?.cancel()
        focusTickerJob = null
        navState.update { current ->
            val timer = current.focusTimer
            val nextSecs = (if (phase == FocusPhase.WORK) timer.workMinutes else timer.breakMinutes).coerceAtLeast(1) * 60
            current.copy(
                focusTimer = timer.copy(
                    phase = phase,
                    remainingSeconds = nextSecs,
                    isRunning = false
                )
            )
        }
    }

    fun updateFocusDurations(workMinutes: Int, breakMinutes: Int) {
        val cleanWork = workMinutes.coerceIn(1, 120)
        val cleanBreak = breakMinutes.coerceIn(1, 60)
        viewModelScope.launch {
            themePreferences.setFocusDurations(cleanWork, cleanBreak)
        }
        navState.update { current ->
            val timer = current.focusTimer
            val updatedRemaining = if (!timer.isRunning) {
                (if (timer.phase == FocusPhase.WORK) cleanWork else cleanBreak) * 60
            } else {
                timer.remainingSeconds
            }
            current.copy(
                focusTimer = timer.copy(
                    workMinutes = cleanWork,
                    breakMinutes = cleanBreak,
                    remainingSeconds = updatedRemaining
                )
            )
        }
    }

    fun markFocusedTaskComplete() {
        val taskId = navState.value.focusTimer.linkedTaskId ?: return
        val existing = uiState.value.allTasks.find { it.id == taskId } ?: return
        focusTickerJob?.cancel()
        focusTickerJob = null
        viewModelScope.launch {
            if (!existing.isCompleted) {
                repository.saveTask(existing.copy(isCompleted = true))
            }
            navState.update { current ->
                current.copy(
                    focusTimer = current.focusTimer.copy(
                        linkedTaskCompleted = true,
                        isRunning = false
                    ),
                    statusBannerMessage = "Completed \"${existing.title}\"!"
                )
            }
        }
    }

    fun minimizeFocusPanel() {
        navState.update { it.copy(focusTimer = it.focusTimer.copy(isPanelExpanded = false)) }
    }

    fun expandFocusPanel() {
        navState.update { it.copy(focusTimer = it.focusTimer.copy(isPanelExpanded = true)) }
    }

    fun stopAndCloseFocus() {
        focusTickerJob?.cancel()
        focusTickerJob = null
        navState.update { current ->
            val timer = current.focusTimer
            current.copy(
                focusTimer = FocusTimerState(
                    workMinutes = timer.workMinutes,
                    breakMinutes = timer.breakMinutes,
                    remainingSeconds = timer.workMinutes * 60,
                    completedSessions = timer.completedSessions,
                    completionEventId = timer.completionEventId
                )
            )
        }
    }

    private fun startFocusTicker() {
        focusTickerJob?.cancel()
        focusTickerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                var finishedPhase: FocusPhase? = null
                var stillRunning = false
                navState.update { current ->
                    val timer = current.focusTimer
                    if (!timer.isRunning) {
                        stillRunning = false
                        current
                    } else if (timer.remainingSeconds > 1) {
                        stillRunning = true
                        current.copy(
                            focusTimer = timer.copy(remainingSeconds = timer.remainingSeconds - 1)
                        )
                    } else {
                        finishedPhase = timer.phase
                        stillRunning = false
                        val nextPhase = if (timer.phase == FocusPhase.WORK) FocusPhase.BREAK else FocusPhase.WORK
                        val nextSeconds = (if (nextPhase == FocusPhase.WORK) timer.workMinutes else timer.breakMinutes) * 60
                        val nextSessions = if (timer.phase == FocusPhase.WORK) timer.completedSessions + 1 else timer.completedSessions
                        val banner = if (timer.phase == FocusPhase.WORK) {
                            "Focus session complete! Time for a ${timer.breakMinutes}m break."
                        } else {
                            "Break finished! Ready for your next focus round."
                        }
                        current.copy(
                            focusTimer = timer.copy(
                                phase = nextPhase,
                                remainingSeconds = nextSeconds,
                                isRunning = false,
                                completedSessions = nextSessions,
                                completionEventId = System.currentTimeMillis()
                            ),
                            statusBannerMessage = banner
                        )
                    }
                }
                if (!stillRunning || finishedPhase != null) break
            }
        }
    }

    fun openSettings() {
        navState.update { it.copy(isSettingsOpen = true) }
    }

    fun closeSettings() {
        navState.update { it.copy(isSettingsOpen = false) }
    }

    fun restoreWorkspaceBackup(backup: WorkspaceBackupData, mode: BackupRestoreMode) {
        viewModelScope.launch {
            try {
                repository.restoreBackup(backup, mode)
                themePreferences.applyPreferencesSnapshot(backup.preferences)
                val folderUri = themePreferences.getAutoBackupFolderUriOnce()
                if (mode == BackupRestoreMode.REPLACE) {
                    AutoBackupManager.markHashAfterRestore(backup, folderUri)
                }
                val summary = "${backup.notes.size} notes, ${backup.tasks.size} tasks, ${backup.mindMapBoards.size} maps"
                val verb = if (mode == BackupRestoreMode.REPLACE) "Restored workspace" else "Merged backup"
                navState.update {
                    it.copy(
                        isSettingsOpen = false,
                        pendingAutoRestore = null,
                        editingNote = null,
                        editingTask = null,
                        quickAddDate = null,
                        activeMindMapBoardId = backup.mindMapBoards.firstOrNull()?.id ?: it.activeMindMapBoardId,
                        selectedMindMapNodeId = null,
                        editingMindMapNodeId = null,
                        statusBannerMessage = "$verb ($summary)"
                    )
                }
            } catch (e: Exception) {
                navState.update {
                    it.copy(
                        pendingAutoRestore = null,
                        statusBannerMessage = "Restore failed: ${e.message ?: "unexpected error"}"
                    )
                }
            }
        }
    }

    fun showStatusMessage(message: String) {
        navState.update { it.copy(statusBannerMessage = message) }
    }

    fun clearStatusBanner() {
        navState.update { it.copy(statusBannerMessage = null) }
    }

    override fun onCleared() {
        focusTickerJob?.cancel()
        debouncedBackupJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val AUTO_BACKUP_DEBOUNCE_MS = 2_500L

        fun provideFactory(
            appContext: Context,
            repository: FolioRepository,
            themePreferences: ThemePreferencesRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return FolioViewModel(appContext.applicationContext, repository, themePreferences) as T
            }
        }
    }
}
