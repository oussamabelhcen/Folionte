package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.BacklinkTargetType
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
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val folder: String,
    val tagsJson: String,
    val colorKey: String,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val checklistJson: String,
    val backlinksJson: String = "[]",
    val dueDateEpochDay: Long?,
    val dueTimeMinutes: Int?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val dueDateEpochDay: Long?,
    val dueTimeMinutes: Int?,
    val priorityKey: String,
    val category: String,
    val subtasksJson: String,
    val isCompleted: Boolean,
    val repeat: String = TaskRepeat.NONE.key,
    val repeatAnchorDay: Int? = null,
    val nextOccurrenceCreated: Boolean = false,
    val sourceNoteId: String?,
    val sourceNoteTitle: String?,
    val sourceChecklistItemId: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "mind_map_boards")
data class MindMapBoardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val layoutDirectionKey: String,
    val isAutoLayout: Boolean,
    val nodesJson: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "note_templates")
data class NoteTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val title: String,
    val content: String,
    val folder: String,
    val tagsJson: String,
    val colorKey: String,
    val checklistJson: String,
    val createdAt: Long
)

object EntityMapper {

    fun NoteEntity.toDomain(): NoteRecord = NoteRecord(
        id = id,
        title = title,
        content = content,
        folder = folder,
        tags = decodeStringList(tagsJson),
        color = NoteColor.fromKey(colorKey),
        isPinned = isPinned,
        isArchived = isArchived,
        checklist = decodeChecklist(checklistJson),
        backlinks = decodeBacklinks(backlinksJson),
        dueDateEpochDay = dueDateEpochDay,
        dueTimeMinutes = dueTimeMinutes,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun NoteRecord.toEntity(): NoteEntity = NoteEntity(
        id = id,
        title = title,
        content = content,
        folder = folder,
        tagsJson = encodeStringList(tags),
        colorKey = color.key,
        isPinned = isPinned,
        isArchived = isArchived,
        checklistJson = encodeChecklist(checklist),
        backlinksJson = encodeBacklinks(backlinks),
        dueDateEpochDay = dueDateEpochDay,
        dueTimeMinutes = dueTimeMinutes,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun TaskEntity.toDomain(): TaskRecord = TaskRecord(
        id = id,
        title = title,
        description = description,
        dueDateEpochDay = dueDateEpochDay,
        dueTimeMinutes = dueTimeMinutes,
        priority = TaskPriority.fromKey(priorityKey),
        category = category,
        subtasks = decodeSubtasks(subtasksJson),
        isCompleted = isCompleted,
        repeat = TaskRepeat.fromKey(repeat),
        repeatAnchorDay = repeatAnchorDay,
        nextOccurrenceCreated = nextOccurrenceCreated,
        sourceNoteId = sourceNoteId,
        sourceNoteTitle = sourceNoteTitle,
        sourceChecklistItemId = sourceChecklistItemId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun TaskRecord.toEntity(): TaskEntity = TaskEntity(
        id = id,
        title = title,
        description = description,
        dueDateEpochDay = dueDateEpochDay,
        dueTimeMinutes = dueTimeMinutes,
        priorityKey = priority.key,
        category = category,
        subtasksJson = encodeSubtasks(subtasks),
        isCompleted = isCompleted,
        repeat = repeat.key,
        repeatAnchorDay = repeatAnchorDay,
        nextOccurrenceCreated = nextOccurrenceCreated,
        sourceNoteId = sourceNoteId,
        sourceNoteTitle = sourceNoteTitle,
        sourceChecklistItemId = sourceChecklistItemId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun MindMapBoardEntity.toDomain(): MindMapBoard = MindMapBoard(
        id = id,
        title = title,
        layoutDirection = MindMapLayoutDirection.fromKey(layoutDirectionKey),
        isAutoLayout = isAutoLayout,
        nodes = decodeMindMapNodes(nodesJson),
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun MindMapBoard.toEntity(): MindMapBoardEntity = MindMapBoardEntity(
        id = id,
        title = title,
        layoutDirectionKey = layoutDirection.key,
        isAutoLayout = isAutoLayout,
        nodesJson = encodeMindMapNodes(nodes),
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun NoteTemplateEntity.toDomain(): NoteTemplate = NoteTemplate(
        id = id,
        name = name,
        description = description,
        title = title,
        content = content,
        folder = folder,
        tags = decodeStringList(tagsJson),
        color = NoteColor.fromKey(colorKey),
        checklistItems = decodeStringList(checklistJson),
        isBuiltIn = false,
        createdAt = createdAt
    )

    fun NoteTemplate.toEntity(): NoteTemplateEntity = NoteTemplateEntity(
        id = id,
        name = name,
        description = description,
        title = title,
        content = content,
        folder = folder,
        tagsJson = encodeStringList(tags),
        colorKey = color.key,
        checklistJson = encodeStringList(checklistItems),
        createdAt = createdAt
    )

    private fun encodeStringList(items: List<String>): String {
        val array = JSONArray()
        items.forEach { array.put(it) }
        return array.toString()
    }

    private fun decodeStringList(json: String): List<String> = runCatching {
        val array = JSONArray(json)
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val value = array.optString(i, "").trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeBacklinks(items: List<NoteBacklink>): String {
        val array = JSONArray()
        items.forEach { link ->
            val obj = JSONObject().apply {
                put("targetId", link.targetId)
                put("targetType", link.targetType.key)
                put("title", link.title)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeBacklinks(json: String): List<NoteBacklink> = runCatching {
        val array = JSONArray(json)
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("targetId")
                if (id.isBlank()) continue
                add(
                    NoteBacklink(
                        targetId = id,
                        targetType = BacklinkTargetType.fromKey(obj.optString("targetType", "note")),
                        title = obj.optString("title", "Untitled")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeChecklist(items: List<ChecklistItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("text", item.text)
                put("isChecked", item.isChecked)
                if (item.dueDateEpochDay != null) put("dueDateEpochDay", item.dueDateEpochDay)
                if (item.dueTimeMinutes != null) put("dueTimeMinutes", item.dueTimeMinutes)
                if (item.linkedTaskId != null) put("linkedTaskId", item.linkedTaskId)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeChecklist(json: String): List<ChecklistItem> = runCatching {
        val array = JSONArray(json)
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    ChecklistItem(
                        id = obj.optString("id"),
                        text = obj.optString("text"),
                        isChecked = obj.optBoolean("isChecked", false),
                        dueDateEpochDay = if (obj.has("dueDateEpochDay") && !obj.isNull("dueDateEpochDay")) {
                            obj.optLong("dueDateEpochDay")
                        } else null,
                        dueTimeMinutes = if (obj.has("dueTimeMinutes") && !obj.isNull("dueTimeMinutes")) {
                            obj.optInt("dueTimeMinutes")
                        } else null,
                        linkedTaskId = if (obj.has("linkedTaskId") && !obj.isNull("linkedTaskId")) {
                            obj.optString("linkedTaskId").takeIf { it.isNotBlank() }
                        } else null
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeSubtasks(items: List<SubtaskItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("isCompleted", item.isCompleted)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeSubtasks(json: String): List<SubtaskItem> = runCatching {
        val array = JSONArray(json)
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    SubtaskItem(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        isCompleted = obj.optBoolean("isCompleted", false)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeMindMapNodes(nodes: List<MindMapNode>): String {
        val array = JSONArray()
        nodes.forEach { node ->
            val obj = JSONObject().apply {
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
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeMindMapNodes(json: String): List<MindMapNode> = runCatching {
        val array = JSONArray(json)
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    MindMapNode(
                        id = obj.optString("id"),
                        parentId = if (obj.has("parentId") && !obj.isNull("parentId")) {
                            obj.optString("parentId").takeIf { it.isNotBlank() }
                        } else null,
                        text = obj.optString("text", "Untitled"),
                        color = BranchColor.fromKey(obj.optString("colorKey", "indigo")),
                        x = obj.optDouble("x", 0.0).toFloat(),
                        y = obj.optDouble("y", 0.0).toFloat(),
                        isCollapsed = obj.optBoolean("isCollapsed", false),
                        linkedTaskId = if (obj.has("linkedTaskId") && !obj.isNull("linkedTaskId")) {
                            obj.optString("linkedTaskId").takeIf { it.isNotBlank() }
                        } else null,
                        status = NodeStatus.fromKey(obj.optString("statusKey", "none")),
                        linkUrl = if (obj.has("linkUrl") && !obj.isNull("linkUrl")) {
                            obj.optString("linkUrl").takeIf { it.isNotBlank() }
                        } else null,
                        imageSource = if (obj.has("imageSource") && !obj.isNull("imageSource")) {
                            obj.optString("imageSource").takeIf { it.isNotBlank() }
                        } else null,
                        orderIndex = obj.optInt("orderIndex", i)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
