package com.example.ui.brainstorming

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.MindMapBoard
import com.example.data.model.MindMapNode
import com.example.data.model.NodeStatus
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecord
import com.example.ui.components.FolioDatePickerDialog
import com.example.ui.components.FolioTimePickerDialog
import com.example.ui.theme.FolioThemeExtras
import com.example.util.CalendarDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BoardsManagerDialog(
    boards: List<MindMapBoard>,
    activeBoardId: String?,
    onSelectBoard: (String) -> Unit,
    onCreateBoard: (String) -> Unit,
    onRenameBoard: (String, String) -> Unit,
    onDuplicateBoard: (String) -> Unit,
    onDeleteBoard: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newBoardTitle by remember { mutableStateOf("") }
    var renamingBoard by remember { mutableStateOf<MindMapBoard?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Mind Map Boards", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Create new board inline row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newBoardTitle,
                        onValueChange = { newBoardTitle = it },
                        placeholder = { Text("New board name…") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_board_title_input")
                    )
                    Button(
                        onClick = {
                            val title = newBoardTitle.trim().ifBlank { "Mind Map ${boards.size + 1}" }
                            onCreateBoard(title)
                            newBoardTitle = ""
                            onDismiss()
                        },
                        modifier = Modifier.testTag("create_board_confirm_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New")
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height((boards.size.coerceIn(1, 5) * 72).dp)
                ) {
                    items(boards, key = { it.id }) { board ->
                        val isActive = board.id == activeBoardId
                        Surface(
                            onClick = {
                                onSelectBoard(board.id)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("board_item_${board.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Hub,
                                    contentDescription = null,
                                    tint = if (isActive) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = board.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${board.nodes.size} ${if (board.nodes.size == 1) "node" else "nodes"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = { renamingBoard = board },
                                    modifier = Modifier.testTag("rename_board_${board.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Rename board",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onDuplicateBoard(board.id)
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("duplicate_board_${board.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Duplicate board",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (boards.size > 1) {
                                    IconButton(
                                        onClick = { onDeleteBoard(board.id) },
                                        modifier = Modifier.testTag("delete_board_${board.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete board",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )

    renamingBoard?.let { target ->
        RenameBoardDialog(
            initialTitle = target.title,
            onConfirm = { newTitle ->
                onRenameBoard(target.id, newTitle)
                renamingBoard = null
            },
            onDismiss = { renamingBoard = null }
        )
    }
}

@Composable
fun RenameBoardDialog(
    initialTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Board") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Board title") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_board_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleaned = title.trim()
                    if (cleaned.isNotEmpty()) onConfirm(cleaned)
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("rename_board_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NodeAttachmentsDialog(
    node: MindMapNode,
    onSave: (status: NodeStatus, linkUrl: String?, imageSource: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var status by remember(node.id) { mutableStateOf(node.status) }
    var linkInput by remember(node.id) { mutableStateOf(node.linkUrl.orEmpty()) }
    var imageSource by remember(node.id) { mutableStateOf(node.imageSource) }
    var imageUrlInput by remember(node.id) {
        mutableStateOf(
            if (node.imageSource != null && !node.imageSource.startsWith("data:image/")) {
                node.imageSource
            } else ""
        )
    }
    var isCompressing by remember { mutableStateOf(false) }
    var urlError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressing = true
            scope.launch {
                val base64 = withContext(Dispatchers.IO) {
                    MindMapExporter.compressUriToBase64DataUrl(context, uri)
                }
                isCompressing = false
                if (base64 != null) {
                    imageSource = base64
                    imageUrlInput = ""
                }
            }
        }
    }

    val decodedBase64 = remember(imageSource) {
        imageSource?.let { MindMapExporter.decodeBase64ImageBitmap(it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Node Details & Attachments", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = node.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Status Badge Selector
                Text(
                    text = "STATUS BADGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NodeStatus.entries.forEach { option ->
                        FilterChip(
                            selected = status == option,
                            onClick = { status = option },
                            label = {
                                Text(
                                    if (option.emoji.isNotEmpty()) "${option.emoji} ${option.label}" else option.label
                                )
                            },
                            modifier = Modifier.testTag("node_status_${option.key}")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Reference URL Link
                Text(
                    text = "REFERENCE LINK",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = linkInput,
                    onValueChange = {
                        linkInput = it
                        urlError = null
                    },
                    placeholder = { Text("https://example.com/doc") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (linkInput.isNotBlank()) {
                            IconButton(onClick = { linkInput = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear URL", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    isError = urlError != null,
                    supportingText = urlError?.let { err -> { Text(err) } },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("node_attachment_url_input")
                )

                val validOpenUrl = remember(linkInput) { MindMapExporter.sanitizeExternalUrl(linkInput) }
                if (validOpenUrl != null) {
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(validOpenUrl)))
                            }
                        },
                        modifier = Modifier.testTag("node_attachment_open_url")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open link in browser")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Image Attachment (URL or Local Photo Picker -> Base64)
                Text(
                    text = "IMAGE ATTACHMENT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isCompressing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("node_attachment_pick_image")
                    ) {
                        Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isCompressing) "Compressing…" else "Upload photo")
                    }

                    if (imageSource != null) {
                        TextButton(
                            onClick = {
                                imageSource = null
                                imageUrlInput = ""
                            },
                            modifier = Modifier.testTag("node_attachment_remove_image")
                        ) {
                            Text("Remove", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                OutlinedTextField(
                    value = imageUrlInput,
                    onValueChange = { value ->
                        imageUrlInput = value
                        val validImg = MindMapExporter.sanitizeExternalUrl(value)
                        if (validImg != null) {
                            imageSource = validImg
                        } else if (value.isBlank() && imageSource?.startsWith("data:image/") != true) {
                            imageSource = null
                        }
                    },
                    placeholder = { Text("Or paste image URL (https://…)") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("node_attachment_image_url_input")
                )

                if (isCompressing) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                } else if (imageSource != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (decodedBase64 != null) {
                            Image(
                                bitmap = decodedBase64,
                                contentDescription = "Attached node image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        } else {
                            AsyncImage(
                                model = imageSource,
                                contentDescription = "Attached node image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitizedLink = if (linkInput.isBlank()) {
                        null
                    } else {
                        val valid = MindMapExporter.sanitizeExternalUrl(linkInput)
                        if (valid == null) {
                            urlError = "Enter a valid http(s) link"
                            return@Button
                        }
                        valid
                    }
                    onSave(status, sanitizedLink, imageSource)
                },
                enabled = !isCompressing,
                modifier = Modifier.testTag("node_attachment_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConvertMindMapNodeToTaskDialog(
    node: MindMapNode,
    existingTask: TaskRecord?,
    onConfirm: (title: String, dueDateEpochDay: Long?, dueTimeMinutes: Int?, priority: TaskPriority) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(node.id) { mutableStateOf(existingTask?.title ?: node.text) }
    var dueDate by remember(node.id) {
        mutableStateOf(existingTask?.dueDateEpochDay ?: CalendarDate.today().toEpochDay())
    }
    var dueTime by remember(node.id) { mutableStateOf(existingTask?.dueTimeMinutes) }
    var priority by remember(node.id) { mutableStateOf(existingTask?.priority ?: TaskPriority.MEDIUM) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val extras = FolioThemeExtras.colors

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingTask != null) "Update Linked Task" else "Convert Node to Task",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mindmap_to_task_title")
                )

                Text(
                    text = "DUE DATE & TIME",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val today = CalendarDate.today().toEpochDay()
                    FilterChip(
                        selected = dueDate == today,
                        onClick = { dueDate = today },
                        label = { Text("Today") }
                    )
                    FilterChip(
                        selected = dueDate == today + 1,
                        onClick = { dueDate = today + 1 },
                        label = { Text("Tomorrow") }
                    )
                    FilterChip(
                        selected = true,
                        onClick = { showDatePicker = true },
                        label = { Text(CalendarDate.formatRelativeDate(dueDate)) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                    FilterChip(
                        selected = dueTime != null,
                        onClick = { showTimePicker = true },
                        label = { Text(dueTime?.let { CalendarDate.formatTimeMinutes(it) } ?: "Add time") },
                        leadingIcon = {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }

                Text(
                    text = "PRIORITY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskPriority.entries.forEach { p ->
                        val palette = extras.priorityPalette(p)
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.container,
                                selectedLabelColor = palette.content,
                                selectedLeadingIconColor = palette.content
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, dueDate, dueTime, priority) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("mindmap_to_task_confirm")
            ) {
                Text(if (existingTask != null) "Update Task" else "Add to Tasks")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        FolioDatePickerDialog(
            initialEpochDay = dueDate,
            onDateSelected = { dueDate = it },
            onDismiss = { showDatePicker = false }
        )
    }
    if (showTimePicker) {
        FolioTimePickerDialog(
            initialTimeMinutes = dueTime,
            onTimeSelected = { dueTime = it },
            onClear = { dueTime = null },
            onDismiss = { showTimePicker = false }
        )
    }
}
