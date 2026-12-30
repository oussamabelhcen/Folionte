package com.example.data.model

import java.util.UUID

enum class WorkspaceSection {
    DASHBOARD,
    NOTES,
    TASKS,
    CALENDAR,
    BRAINSTORMING
}

enum class BacklinkTargetType(val key: String) {
    NOTE("note"),
    MIND_MAP("mindmap");

    companion object {
        fun fromKey(key: String): BacklinkTargetType =
            entries.find { it.key == key } ?: NOTE
    }
}

data class NoteBacklink(
    val targetId: String,
    val targetType: BacklinkTargetType,
    val title: String
)

data class NoteTemplate(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val title: String,
    val content: String,
    val folder: String = "Personal",
    val tags: List<String> = emptyList(),
    val color: NoteColor = NoteColor.DEFAULT,
    val checklistItems: List<String> = emptyList(),
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

enum class NoteColor(val key: String, val label: String) {
    DEFAULT("default", "Paper"),
    SUNBEAM("sunbeam", "Sunbeam"),
    SAGE("sage", "Sage"),
    SKY("sky", "Sky"),
    ROSE("rose", "Rose"),
    LAVENDER("lavender", "Lavender"),
    SAND("sand", "Sand");

    companion object {
        fun fromKey(key: String): NoteColor = entries.find { it.key == key } ?: DEFAULT
    }
}

enum class TaskPriority(val key: String, val label: String, val sortRank: Int) {
    HIGH("high", "High", 0),
    MEDIUM("medium", "Medium", 1),
    LOW("low", "Low", 2);

    companion object {
        fun fromKey(key: String): TaskPriority = entries.find { it.key == key } ?: MEDIUM
    }
}

enum class TaskRepeat(val key: String, val label: String) {
    NONE("none", "None"),
    DAILY("daily", "Daily"),
    WEEKLY("weekly", "Weekly"),
    MONTHLY("monthly", "Monthly");

    companion object {
        fun fromKey(key: String?): TaskRepeat =
            entries.find { it.key.equals(key, ignoreCase = true) } ?: NONE
    }
}

enum class TaskFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed")
}

enum class CalendarViewMode(val label: String) {
    MONTH("Month"),
    WEEK("Week"),
    DAY("Day")
}

data class ChecklistItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isChecked: Boolean = false,
    val dueDateEpochDay: Long? = null,
    val dueTimeMinutes: Int? = null,
    val linkedTaskId: String? = null
)

data class SubtaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val isCompleted: Boolean = false
)

data class NoteRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val content: String = "",
    val folder: String = "Personal",
    val tags: List<String> = emptyList(),
    val color: NoteColor = NoteColor.DEFAULT,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val checklist: List<ChecklistItem> = emptyList(),
    val backlinks: List<NoteBacklink> = emptyList(),
    val dueDateEpochDay: Long? = null,
    val dueTimeMinutes: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class TaskRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val description: String = "",
    val dueDateEpochDay: Long? = null,
    val dueTimeMinutes: Int? = null,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val category: String = "General",
    val subtasks: List<SubtaskItem> = emptyList(),
    val isCompleted: Boolean = false,
    val repeat: TaskRepeat = TaskRepeat.NONE,
    val repeatAnchorDay: Int? = null,
    val nextOccurrenceCreated: Boolean = false,
    val sourceNoteId: String? = null,
    val sourceNoteTitle: String? = null,
    val sourceChecklistItemId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

sealed interface CalendarEntry {
    val id: String
    val title: String
    val epochDay: Long
    val timeMinutes: Int?

    data class TaskEntry(val task: TaskRecord) : CalendarEntry {
        override val id: String = "task_${task.id}"
        override val title: String = task.title
        override val epochDay: Long = task.dueDateEpochDay ?: 0L
        override val timeMinutes: Int? = task.dueTimeMinutes
    }

    data class NoteEntry(val note: NoteRecord) : CalendarEntry {
        override val id: String = "note_${note.id}"
        override val title: String = note.title.ifBlank { "Untitled note" }
        override val epochDay: Long = note.dueDateEpochDay ?: 0L
        override val timeMinutes: Int? = note.dueTimeMinutes
    }
}

enum class MindMapLayoutDirection(val key: String, val label: String) {
    LEFT_TO_RIGHT("ltr", "Left → Right"),
    TOP_TO_BOTTOM("ttb", "Top → Bottom");

    companion object {
        fun fromKey(key: String): MindMapLayoutDirection =
            entries.find { it.key == key } ?: LEFT_TO_RIGHT
    }
}

enum class BranchColor(val key: String, val label: String) {
    INDIGO("indigo", "Indigo"),
    CORAL("coral", "Coral"),
    EMERALD("emerald", "Emerald"),
    AMBER("amber", "Amber"),
    VIOLET("violet", "Violet"),
    TEAL("teal", "Teal"),
    ROSE("rose", "Rose"),
    SLATE("slate", "Slate");

    companion object {
        fun fromKey(key: String): BranchColor = entries.find { it.key == key } ?: INDIGO

        fun nextForBranchIndex(index: Int): BranchColor {
            val palette = listOf(INDIGO, CORAL, EMERALD, AMBER, VIOLET, TEAL, ROSE)
            return palette[Math.floorMod(index, palette.size)]
        }
    }
}

enum class NodeStatus(val key: String, val label: String, val emoji: String) {
    NONE("none", "None", ""),
    PRIORITY("priority", "Priority", "\uD83D\uDD25"),
    IN_PROGRESS("in_progress", "In Progress", "\u23F3"),
    DONE("done", "Done", "\u2705"),
    IDEA("idea", "Idea", "\uD83D\uDCA1");

    companion object {
        fun fromKey(key: String): NodeStatus = entries.find { it.key == key } ?: NONE
    }
}

data class MindMapNode(
    val id: String = UUID.randomUUID().toString(),
    val parentId: String? = null,
    val text: String = "New Idea",
    val color: BranchColor = BranchColor.INDIGO,
    val x: Float = 0f,
    val y: Float = 0f,
    val isCollapsed: Boolean = false,
    val linkedTaskId: String? = null,
    val status: NodeStatus = NodeStatus.NONE,
    val linkUrl: String? = null,
    val imageSource: String? = null,
    val orderIndex: Int = 0
)

data class MindMapBoard(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Mind Map",
    val layoutDirection: MindMapLayoutDirection = MindMapLayoutDirection.LEFT_TO_RIGHT,
    val isAutoLayout: Boolean = true,
    val nodes: List<MindMapNode> = listOf(
        MindMapNode(
            parentId = null,
            text = "Central Idea",
            color = BranchColor.INDIGO,
            x = 0f,
            y = 0f,
            orderIndex = 0
        )
    ),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class FocusPhase(val label: String) {
    WORK("Focus"),
    BREAK("Break")
}

data class FocusTimerState(
    val linkedTaskId: String? = null,
    val linkedTaskTitle: String = "",
    val linkedTaskCompleted: Boolean = false,
    val phase: FocusPhase = FocusPhase.WORK,
    val workMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val isPanelExpanded: Boolean = false,
    val completedSessions: Int = 0,
    val completionEventId: Long = 0L
) {
    val totalPhaseSeconds: Int
        get() = (if (phase == FocusPhase.WORK) workMinutes else breakMinutes).coerceAtLeast(1) * 60

    val progress: Float
        get() = (1f - remainingSeconds.toFloat() / totalPhaseSeconds.toFloat()).coerceIn(0f, 1f)

    val isActiveSession: Boolean
        get() = linkedTaskId != null || isRunning || remainingSeconds < totalPhaseSeconds

    fun formattedCountdown(): String {
        val clamped = remainingSeconds.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
    }
}

data class UserPreferencesSnapshot(
    val isDarkMode: Boolean? = null,
    val focusWorkMinutes: Int = 25,
    val focusBreakMinutes: Int = 5,
    val languageCode: String = "en",
    val voiceInputLanguageTag: String? = null
)

data class WorkspaceBackupData(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val preferences: UserPreferencesSnapshot = UserPreferencesSnapshot(),
    val notes: List<NoteRecord> = emptyList(),
    val tasks: List<TaskRecord> = emptyList(),
    val mindMapBoards: List<MindMapBoard> = emptyList(),
    val customTemplates: List<NoteTemplate> = emptyList()
)

enum class BackupRestoreMode {
    REPLACE,
    MERGE
}

sealed interface BackupParseResult {
    data class Success(val data: WorkspaceBackupData) : BackupParseResult
    data class Error(val message: String) : BackupParseResult
}

data class AutoBackupFileInfo(
    val uriString: String,
    val displayName: String,
    val lastModifiedMillis: Long
)

data class AutoBackupState(
    val folderUri: String? = null,
    val folderDisplayName: String? = null,
    val lastBackupAtMillis: Long? = null,
    val lastError: String? = null,
    val isPrompted: Boolean = true,
    val isLoaded: Boolean = false,
    val isWorking: Boolean = false
)

data class PendingAutoRestore(
    val backup: WorkspaceBackupData,
    val fileName: String,
    val availableFiles: List<AutoBackupFileInfo> = emptyList(),
    val isFreshInstallPrompt: Boolean = false
)



