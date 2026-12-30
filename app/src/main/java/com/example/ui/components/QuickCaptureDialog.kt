package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ChecklistItem
import com.example.data.model.NoteColor
import com.example.data.model.NoteRecord
import com.example.data.model.NoteTemplate
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecord
import com.example.security.SyncDialogSecureFlag
import com.example.ui.i18n.FolioStrings
import com.example.ui.theme.FolioThemeExtras
import com.example.util.CalendarDate

enum class QuickCaptureMode(val label: String) {
    NOTE("Note"),
    TASK("Task")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickCaptureDialog(
    initialMode: QuickCaptureMode,
    availableFolders: List<String>,
    templates: List<NoteTemplate>,
    onSaveNote: (NoteRecord) -> Unit,
    onSaveTask: (TaskRecord) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(initialMode) }

    // Note fields
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var noteFolder by remember { mutableStateOf(availableFolders.firstOrNull() ?: "Personal") }
    var noteTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var noteColor by remember { mutableStateOf(NoteColor.DEFAULT) }
    var noteChecklist by remember { mutableStateOf<List<ChecklistItem>>(emptyList()) }
    var showTemplateMenu by remember { mutableStateOf(false) }

    // Task fields
    var taskTitle by remember { mutableStateOf("") }
    var taskDescription by remember { mutableStateOf("") }
    var taskDueDate by remember { mutableStateOf<Long?>(CalendarDate.today().toEpochDay()) }
    var taskPriority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var showDatePicker by remember { mutableStateOf(false) }

    val strings = FolioStrings.current
    val focusRequester = remember { FocusRequester() }
    val extras = FolioThemeExtras.colors

    LaunchedEffect(mode) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SyncDialogSecureFlag()
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("quick_capture_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Bolt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = strings.quickCapture,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.quickCaptureSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("quick_capture_close")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = strings.cancel)
                    }
                }

                // Mode Switcher: Note vs Task
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    QuickCaptureMode.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = mode == item,
                            onClick = { mode = item },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = QuickCaptureMode.entries.size
                            ),
                            icon = {
                                Icon(
                                    imageVector = if (item == QuickCaptureMode.NOTE) {
                                        Icons.Outlined.Description
                                    } else {
                                        Icons.Outlined.TaskAlt
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("quick_capture_mode_${item.name.lowercase()}")
                        ) {
                            Text(if (item == QuickCaptureMode.NOTE) strings.note else strings.task)
                        }
                    }
                }

                if (mode == QuickCaptureMode.NOTE) {
                    // Folder & Use Template bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            availableFolders.take(3).forEach { folder ->
                                FilterChip(
                                    selected = noteFolder == folder,
                                    onClick = { noteFolder = folder },
                                    label = { Text(folder) },
                                    leadingIcon = if (noteFolder == folder) {
                                        { Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    } else null
                                )
                            }
                        }

                        Box {
                            TextButton(
                                onClick = { showTemplateMenu = true },
                                modifier = Modifier.testTag("quick_capture_template_button")
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.templates)
                            }
                            DropdownMenu(
                                expanded = showTemplateMenu,
                                onDismissRequest = { showTemplateMenu = false }
                            ) {
                                templates.forEach { tpl ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(tpl.name, style = MaterialTheme.typography.titleSmall)
                                                if (tpl.description.isNotBlank()) {
                                                    Text(
                                                        tpl.description,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            noteTitle = tpl.title
                                            noteBody = tpl.content
                                            noteFolder = tpl.folder
                                            noteTags = tpl.tags
                                            noteColor = tpl.color
                                            noteChecklist = tpl.checklistItems.map { ChecklistItem(text = it) }
                                            showTemplateMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        placeholder = { Text(strings.noteTitlePlaceholder) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("quick_capture_note_title")
                    )

                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        placeholder = { Text(strings.noteBodyPlaceholder) },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_capture_note_body")
                    )

                    if (noteChecklist.isNotEmpty()) {
                        Text(
                            text = "Includes ${noteChecklist.size} checklist items from template",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    // Task Quick Capture
                    OutlinedTextField(
                        value = taskTitle,
                        onValueChange = { taskTitle = it },
                        placeholder = { Text(strings.whatNeedsDone) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("quick_capture_task_title")
                    )

                    OutlinedTextField(
                        value = taskDescription,
                        onValueChange = { taskDescription = it },
                        placeholder = { Text(strings.optionalDetails) },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    val today = CalendarDate.today().toEpochDay()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = taskDueDate == today,
                            onClick = { taskDueDate = today },
                            label = { Text(strings.today) }
                        )
                        FilterChip(
                            selected = taskDueDate == today + 1,
                            onClick = { taskDueDate = today + 1 },
                            label = { Text(strings.tomorrow) }
                        )
                        FilterChip(
                            selected = taskDueDate != null && taskDueDate != today && taskDueDate != today + 1,
                            onClick = { showDatePicker = true },
                            label = {
                                Text(
                                    taskDueDate?.let { strings.formatRelativeDate(it) } ?: strings.attachDueDate
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Event, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        )
                        if (taskDueDate != null) {
                            FilterChip(
                                selected = false,
                                onClick = { taskDueDate = null },
                                label = { Text(strings.noDate) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskPriority.entries.forEach { p ->
                            val palette = extras.priorityPalette(p)
                            FilterChip(
                                selected = taskPriority == p,
                                onClick = { taskPriority = p },
                                label = { Text(strings.priorityLabel(p)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(14.dp))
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text(strings.cancel) }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (mode == QuickCaptureMode.NOTE) {
                                onSaveNote(
                                    NoteRecord(
                                        title = noteTitle.trim(),
                                        content = noteBody.trim(),
                                        folder = noteFolder,
                                        tags = noteTags,
                                        color = noteColor,
                                        checklist = noteChecklist
                                    )
                                )
                            } else {
                                onSaveTask(
                                    TaskRecord(
                                        title = taskTitle.trim(),
                                        description = taskDescription.trim(),
                                        dueDateEpochDay = taskDueDate,
                                        priority = taskPriority
                                    )
                                )
                            }
                            onDismiss()
                        },
                        enabled = if (mode == QuickCaptureMode.NOTE) {
                            noteTitle.isNotBlank() || noteBody.isNotBlank() || noteChecklist.isNotEmpty()
                        } else {
                            taskTitle.isNotBlank()
                        },
                        modifier = Modifier.testTag("quick_capture_save_button")
                    ) {
                        Text(if (mode == QuickCaptureMode.NOTE) strings.saveNote else strings.addTask)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        FolioDatePickerDialog(
            initialEpochDay = taskDueDate,
            onDateSelected = { taskDueDate = it },
            onClear = { taskDueDate = null },
            onDismiss = { showDatePicker = false }
        )
    }
}
