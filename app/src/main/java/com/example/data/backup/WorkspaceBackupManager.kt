package com.example.data.backup

import com.example.data.model.BacklinkTargetType
import com.example.data.model.BackupParseResult
import com.example.data.model.BranchColor
import com.example.data.model.ChecklistItem
import com.example.data.model.MindMapBoard
import com.example.data.model.MindMapLayoutDirection
import com.example.data.model.MindMapNode
import com.example.data.model.NodeStatus
import com.example.data.model.NoteBacklink
import com.example.data.model.NoteColor
import com.example.data.model.NoteRecord
import com.example.data.model.NoteTemplate
import com.example.data.model.SubtaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecord
import com.example.data.model.TaskRepeat
import com.example.data.model.UserPreferencesSnapshot
import com.example.data.model.WorkspaceBackupData
import com.example.util.CalendarDate
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Serializes, validates, and parses full Folio workspace JSON backups
 * covering Notes, Tasks, Mind Map Boards, Custom Templates, and Preferences.
 */
object WorkspaceBackupManager {

    private const val CURRENT_SCHEMA_VERSION = 1

    fun suggestedFilename(today: CalendarDate = CalendarDate.today()): String {
        return String.format(
            Locale.US,
            "workspace-backup-%04d-%02d-%02d.json",
            today.year,
            today.month,
            today.day
        )
    }

    fun encodeToJson(backup: WorkspaceBackupData): String {
        val root = JSONObject().apply {
            put("app", "Folio")
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAt", backup.exportedAt)
            put("preferences", JSONObject().apply {
                if (backup.preferences.isDarkMode != null) {
                    put("isDarkMode", backup.preferences.isDarkMode)
                } else {
                    put("isDarkMode", JSONObject.NULL)
                }
                put("focusWorkMinutes", backup.preferences.focusWorkMinutes.coerceIn(1, 120))
                put("focusBreakMinutes", backup.preferences.focusBreakMinutes.coerceIn(1, 60))
                put("languageCode", backup.preferences.languageCode.ifBlank { "en" })
                if (!backup.preferences.voiceInputLanguageTag.isNullOrBlank()) {
                    put("voiceInputLanguageTag", backup.preferences.voiceInputLanguageTag)
                }
            })
            put("notes", JSONArray().apply {
                backup.notes.forEach { put(encodeNote(it)) }
            })
            put("tasks", JSONArray().apply {
                backup.tasks.forEach { put(encodeTask(it)) }
            })
            put("mindMapBoards", JSONArray().apply {
                backup.mindMapBoards.forEach { put(encodeBoard(it)) }
            })
            put("customTemplates", JSONArray().apply {
                backup.customTemplates.forEach { put(encodeTemplate(it)) }
            })
        }
        return root.toString(2)
    }

    fun parseAndValidate(rawJson: String): BackupParseResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return BackupParseResult.Error("The selected file is empty.")
        }

        val root = try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            return BackupParseResult.Error("Invalid JSON file. Please select a valid Folio backup (.json).")
        }

        val recognizedKeys = listOf("notes", "tasks", "mindMapBoards", "customTemplates", "preferences")
        if (recognizedKeys.none { root.has(it) }) {
            return BackupParseResult.Error("This JSON file does not contain Folio workspace backup data.")
        }

        return try {
            val schemaVersion = root.optInt("schemaVersion", CURRENT_SCHEMA_VERSION)
            val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())

            val prefsObj = root.optJSONObject("preferences")
            val preferences = UserPreferencesSnapshot(
                isDarkMode = if (prefsObj != null && prefsObj.has("isDarkMode") && !prefsObj.isNull("isDarkMode")) {
                    prefsObj.optBoolean("isDarkMode")
                } else null,
                focusWorkMinutes = (prefsObj?.optInt("focusWorkMinutes", 25) ?: 25).coerceIn(1, 120),
                focusBreakMinutes = (prefsObj?.optInt("focusBreakMinutes", 5) ?: 5).coerceIn(1, 60),
                languageCode = prefsObj?.optString("languageCode", "en")?.ifBlank { "en" } ?: "en",
                voiceInputLanguageTag = prefsObj?.let { optNullableString(it, "voiceInputLanguageTag") }
            )

            val notes = parseArrayStrict(root, "notes") { decodeNote(it) }
                ?: return BackupParseResult.Error("Invalid 'notes' format in backup file.")
            val tasks = parseArrayStrict(root, "tasks") { decodeTask(it) }
                ?: return BackupParseResult.Error("Invalid 'tasks' format in backup file.")
            val boards = parseArrayStrict(root, "mindMapBoards") { decodeBoard(it) }
                ?: return BackupParseResult.Error("Invalid 'mindMapBoards' format in backup file.")
            val templates = parseArrayStrict(root, "customTemplates") { decodeTemplate(it) }
                ?: return BackupParseResult.Error("Invalid 'customTemplates' format in backup file.")

            BackupParseResult.Success(
                WorkspaceBackupData(
                    schemaVersion = schemaVersion,
                    exportedAt = exportedAt,
                    preferences = preferences,
                    notes = notes,
                    tasks = tasks,
                    mindMapBoards = boards,
                    customTemplates = templates
                )
            )
        } catch (e: Exception) {
            BackupParseResult.Error("Failed to read backup data: ${e.message ?: "malformed structure"}")
        }
    }

    private fun <T> parseArrayStrict(
        root: JSONObject,
        key: String,
        mapper: (JSONObject) -> T
    ): List<T>? {
        if (!root.has(key) || root.isNull(key)) return emptyList()
        val array = root.optJSONArray(key) ?: return null
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(mapper(obj))
            }
        }
    }

    private fun encodeNote(note: NoteRecord): JSONObject = JSONObject().apply {
        put("id", note.id)
        put("title", note.title)
        put("content", note.content)
        put("folder", note.folder)
        put("tags", JSONArray().apply { note.tags.forEach { put(it) } })
        put("colorKey", note.color.key)
        put("isPinned", note.isPinned)
        put("isArchived", note.isArchived)
        put("checklist", JSONArray().apply {
            note.checklist.forEach { item ->
                put(JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("isChecked", item.isChecked)
                    if (item.dueDateEpochDay != null) put("dueDateEpochDay", item.dueDateEpochDay)
                    if (item.dueTimeMinutes != null) put("dueTimeMinutes", item.dueTimeMinutes)
                    if (item.linkedTaskId != null) put("linkedTaskId", item.linkedTaskId)
                })
            }
        })
        put("backlinks", JSONArray().apply {
            note.backlinks.forEach { link ->
                put(JSONObject().apply {
                    put("targetId", link.targetId)
                    put("targetType", link.targetType.key)
                    put("title", link.title)
                })
            }
        })
        if (note.dueDateEpochDay != null) put("dueDateEpochDay", note.dueDateEpochDay)
        if (note.dueTimeMinutes != null) put("dueTimeMinutes", note.dueTimeMinutes)
        put("createdAt", note.createdAt)
        put("updatedAt", note.updatedAt)
    }

    private fun decodeNote(obj: JSONObject): NoteRecord {
        val now = System.currentTimeMillis()
        val tags = decodeStringArray(obj.optJSONArray("tags"))
        val checklistArray = obj.optJSONArray("checklist")
        val checklist = buildList {
            if (checklistArray != null) {
                for (i in 0 until checklistArray.length()) {
                    val item = checklistArray.optJSONObject(i) ?: continue
                    add(
                        ChecklistItem(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            text = item.optString("text", ""),
                            isChecked = item.optBoolean("isChecked", false),
                            dueDateEpochDay = optNullableLong(item, "dueDateEpochDay"),
                            dueTimeMinutes = optNullableInt(item, "dueTimeMinutes"),
                            linkedTaskId = optNullableString(item, "linkedTaskId")
                        )
                    )
                }
            }
        }
        val backlinksArray = obj.optJSONArray("backlinks")
        val backlinks = buildList {
            if (backlinksArray != null) {
                for (i in 0 until backlinksArray.length()) {
                    val item = backlinksArray.optJSONObject(i) ?: continue
                    val targetId = item.optString("targetId")
                    if (targetId.isBlank()) continue
                    add(
                        NoteBacklink(
                            targetId = targetId,
                            targetType = BacklinkTargetType.fromKey(item.optString("targetType", "note")),
                            title = item.optString("title", "Untitled")
                        )
                    )
                }
            }
        }
        return NoteRecord(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            title = obj.optString("title", ""),
            content = obj.optString("content", ""),
            folder = obj.optString("folder", "Personal").ifBlank { "Personal" },
            tags = tags,
            color = NoteColor.fromKey(obj.optString("colorKey", "default")),
            isPinned = obj.optBoolean("isPinned", false),
            isArchived = obj.optBoolean("isArchived", false),
            checklist = checklist,
            backlinks = backlinks,
            dueDateEpochDay = optNullableLong(obj, "dueDateEpochDay"),
            dueTimeMinutes = optNullableInt(obj, "dueTimeMinutes"),
            createdAt = obj.optLong("createdAt", now),
            updatedAt = obj.optLong("updatedAt", now)
        )
    }

    private fun encodeTask(task: TaskRecord): JSONObject = JSONObject().apply {
        put("id", task.id)
        put("title", task.title)
        put("description", task.description)
        if (task.dueDateEpochDay != null) put("dueDateEpochDay", task.dueDateEpochDay)
        if (task.dueTimeMinutes != null) put("dueTimeMinutes", task.dueTimeMinutes)
        put("priorityKey", task.priority.key)
        put("category", task.category)
        put("subtasks", JSONArray().apply {
            task.subtasks.forEach { sub ->
                put(JSONObject().apply {
                    put("id", sub.id)
                    put("title", sub.title)
                    put("isCompleted", sub.isCompleted)
                })
            }
        })
        put("isCompleted", task.isCompleted)
        put("repeat", task.repeat.key)
        if (task.repeatAnchorDay != null) put("repeatAnchorDay", task.repeatAnchorDay)
        put("nextOccurrenceCreated", task.nextOccurrenceCreated)
        if (task.sourceNoteId != null) put("sourceNoteId", task.sourceNoteId)
        if (task.sourceNoteTitle != null) put("sourceNoteTitle", task.sourceNoteTitle)
        if (task.sourceChecklistItemId != null) put("sourceChecklistItemId", task.sourceChecklistItemId)
        put("createdAt", task.createdAt)
        put("updatedAt", task.updatedAt)
    }

    private fun decodeTask(obj: JSONObject): TaskRecord {
        val now = System.currentTimeMillis()
        val subArray = obj.optJSONArray("subtasks")
        val subtasks = buildList {
            if (subArray != null) {
                for (i in 0 until subArray.length()) {
                    val item = subArray.optJSONObject(i) ?: continue
                    add(
                        SubtaskItem(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            title = item.optString("title", ""),
                            isCompleted = item.optBoolean("isCompleted", false)
                        )
                    )
                }
            }
        }
        return TaskRecord(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            title = obj.optString("title", "Untitled Task"),
            description = obj.optString("description", ""),
            dueDateEpochDay = optNullableLong(obj, "dueDateEpochDay"),
            dueTimeMinutes = optNullableInt(obj, "dueTimeMinutes"),
            priority = TaskPriority.fromKey(obj.optString("priorityKey", "medium")),
            category = obj.optString("category", "General").ifBlank { "General" },
            subtasks = subtasks,
            isCompleted = obj.optBoolean("isCompleted", false),
            repeat = TaskRepeat.fromKey(obj.optString("repeat", "none")),
            repeatAnchorDay = optNullableInt(obj, "repeatAnchorDay"),
            nextOccurrenceCreated = obj.optBoolean("nextOccurrenceCreated", false),
            sourceNoteId = optNullableString(obj, "sourceNoteId"),
            sourceNoteTitle = optNullableString(obj, "sourceNoteTitle"),
            sourceChecklistItemId = optNullableString(obj, "sourceChecklistItemId"),
            createdAt = obj.optLong("createdAt", now),
            updatedAt = obj.optLong("updatedAt", now)
        )
    }

    private fun encodeBoard(board: MindMapBoard): JSONObject = JSONObject().apply {
        put("id", board.id)
        put("title", board.title)
        put("layoutDirectionKey", board.layoutDirection.key)
        put("isAutoLayout", board.isAutoLayout)
        put("nodes", JSONArray().apply {
            board.nodes.forEach { node ->
                put(JSONObject().apply {
                    put("id", node.id)
                    if (node.parentId != null) put("parentId", node.parentId)
                    put("text", node.text)
                    put("colorKey", node.color.key)
                    put("x", node.x.toDouble())
                    put("y", node.y.toDouble())
                    put("isCollapsed", node.isCollapsed)
                    if (node.linkedTaskId != null) put("linkedTaskId", node.linkedTaskId)
                    put("statusKey", node.status.key)
                    if (node.linkUrl != null) put("linkUrl", node.linkUrl)
                    if (node.imageSource != null) put("imageSource", node.imageSource)
                    put("orderIndex", node.orderIndex)
                })
            }
        })
        put("createdAt", board.createdAt)
        put("updatedAt", board.updatedAt)
    }

    private fun decodeBoard(obj: JSONObject): MindMapBoard {
        val now = System.currentTimeMillis()
        val nodesArray = obj.optJSONArray("nodes")
        val nodes = buildList {
            if (nodesArray != null) {
                for (i in 0 until nodesArray.length()) {
                    val item = nodesArray.optJSONObject(i) ?: continue
                    add(
                        MindMapNode(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            parentId = optNullableString(item, "parentId"),
                            text = item.optString("text", "Untitled"),
                            color = BranchColor.fromKey(item.optString("colorKey", "indigo")),
                            x = item.optDouble("x", 0.0).toFloat(),
                            y = item.optDouble("y", 0.0).toFloat(),
                            isCollapsed = item.optBoolean("isCollapsed", false),
                            linkedTaskId = optNullableString(item, "linkedTaskId"),
                            status = NodeStatus.fromKey(item.optString("statusKey", "none")),
                            linkUrl = optNullableString(item, "linkUrl"),
                            imageSource = optNullableString(item, "imageSource"),
                            orderIndex = item.optInt("orderIndex", i)
                        )
                    )
                }
            }
        }.ifEmpty {
            listOf(MindMapNode(parentId = null, text = obj.optString("title", "Central Idea")))
        }
        return MindMapBoard(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            title = obj.optString("title", "Untitled Mind Map").ifBlank { "Untitled Mind Map" },
            layoutDirection = MindMapLayoutDirection.fromKey(obj.optString("layoutDirectionKey", "ltr")),
            isAutoLayout = obj.optBoolean("isAutoLayout", true),
            nodes = nodes,
            createdAt = obj.optLong("createdAt", now),
            updatedAt = obj.optLong("updatedAt", now)
        )
    }

    private fun encodeTemplate(template: NoteTemplate): JSONObject = JSONObject().apply {
        put("id", template.id)
        put("name", template.name)
        put("description", template.description)
        put("title", template.title)
        put("content", template.content)
        put("folder", template.folder)
        put("tags", JSONArray().apply { template.tags.forEach { put(it) } })
        put("colorKey", template.color.key)
        put("checklistItems", JSONArray().apply { template.checklistItems.forEach { put(it) } })
        put("createdAt", template.createdAt)
    }

    private fun decodeTemplate(obj: JSONObject): NoteTemplate {
        val now = System.currentTimeMillis()
        return NoteTemplate(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = obj.optString("name", "Custom Template").ifBlank { "Custom Template" },
            description = obj.optString("description", ""),
            title = obj.optString("title", ""),
            content = obj.optString("content", ""),
            folder = obj.optString("folder", "Personal").ifBlank { "Personal" },
            tags = decodeStringArray(obj.optJSONArray("tags")),
            color = NoteColor.fromKey(obj.optString("colorKey", "default")),
            checklistItems = decodeStringArray(obj.optJSONArray("checklistItems")),
            isBuiltIn = false,
            createdAt = obj.optLong("createdAt", now)
        )
    }

    private fun decodeStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                val value = array.optString(i, "").trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }

    private fun optNullableLong(obj: JSONObject, key: String): Long? =
        if (obj.has(key) && !obj.isNull(key)) obj.optLong(key) else null

    private fun optNullableInt(obj: JSONObject, key: String): Int? =
        if (obj.has(key) && !obj.isNull(key)) obj.optInt(key) else null

    private fun optNullableString(obj: JSONObject, key: String): String? =
        if (obj.has(key) && !obj.isNull(key)) obj.optString(key).takeIf { it.isNotBlank() } else null
}
