package com.example.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SubtaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecord
import com.example.data.model.TaskRepeat
import com.example.security.SyncDialogSecureFlag
import com.example.ui.components.FolioDatePickerDialog
import com.example.ui.components.FolioTimePickerDialog
import com.example.ui.i18n.FolioStrings
import com.example.ui.theme.FolioThemeExtras
import com.example.util.CalendarDate
import com.example.util.VoiceInputHelper
import com.example.util.VoiceInputLanguage
import com.example.util.rememberVoiceInputLauncher
import kotlinx.coroutines.launch

private enum class TaskVoiceTarget { TITLE, DESCRIPTION }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorDialog(
    initialTask: TaskRecord,
    isExistingTask: Boolean = initialTask.title.isNotBlank(),
    voiceInputLanguage: VoiceInputLanguage = VoiceInputLanguage.EN_US,
    onSelectVoiceInputLanguage: (VoiceInputLanguage) -> Unit = {},
    onDraftChange: (TaskRecord) -> Unit = {},
    onSave: (TaskRecord) -> Unit,
    onDelete: (String) -> Unit,
    onOpenSourceNote: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialTask.id) { mutableStateOf(initialTask) }
    val latestDraft by rememberUpdatedState(draft)
    val latestOnDraftChange by rememberUpdatedState(onDraftChange)

    LaunchedEffect(draft) {
        latestOnDraftChange(draft)
    }
    DisposableEffect(initialTask.id) {
        onDispose {
            latestOnDraftChange(latestDraft)
        }
    }
    var newSubtaskTitle by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var voiceTarget by remember { mutableStateOf(TaskVoiceTarget.TITLE) }

    val strings = FolioStrings.current
    val extras = FolioThemeExtras.colors
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val suggestedCategories = listOf("General", "Work", "Personal", "Design", "Health")

    val launchVoiceInput = rememberVoiceInputLauncher(
        strings = strings,
        voiceLanguage = voiceInputLanguage,
        onTextRecognized = { spoken ->
            draft = when (voiceTarget) {
                TaskVoiceTarget.TITLE -> draft.copy(
                    title = VoiceInputHelper.appendSpokenText(draft.title, spoken)
                )
                TaskVoiceTarget.DESCRIPTION -> draft.copy(
                    description = VoiceInputHelper.appendSpokenText(draft.description, spoken)
                )
            }
        },
        onUnavailable = {
            scope.launch { snackbarHostState.showSnackbar(strings.voiceInputUnavailable) }
        },
        onNoMatch = {
            scope.launch { snackbarHostState.showSnackbar(strings.voiceInputNoMatch) }
        }
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        SyncDialogSecureFlag()
        BackHandler(onBack = onDismiss)

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("task_editor_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Close task editor"
                            )
                        }
                        Text(
                            text = if (!isExistingTask) "New Task" else "Edit Task",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isExistingTask) {
                            IconButton(
                                onClick = { onDelete(draft.id) },
                                modifier = Modifier.testTag("task_editor_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete task",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Button(
                            onClick = { onSave(draft) },
                            enabled = draft.title.isNotBlank(),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("task_editor_save_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Source Note Link Banner if synced
                    if (draft.sourceNoteId != null) {
                        Surface(
                            onClick = {
                                val noteId = draft.sourceNoteId ?: return@Surface
                                onSave(draft)
                                onOpenSourceNote(noteId)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = extras.noteBadgeContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = extras.noteBadgeContent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Synced from Note: ${draft.sourceNoteTitle ?: "Open source"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extras.noteBadgeContent
                                )
                            }
                        }
                    }

                    // Completion toggle for existing task
                    if (isExistingTask) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Checkbox(
                                checked = draft.isCompleted,
                                onCheckedChange = { draft = draft.copy(isCompleted = it) }
                            )
                            Text(
                                text = if (draft.isCompleted) "Marked as completed" else "Mark as completed",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draft.title,
                        onValueChange = { draft = draft.copy(title = it) },
                        label = { Text("Task title") },
                        placeholder = { Text("e.g. Finalize Q2 roadmap deck") },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    voiceTarget = TaskVoiceTarget.TITLE
                                    launchVoiceInput()
                                },
                                modifier = Modifier.testTag("task_editor_title_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = strings.voiceInput,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_editor_title_input")
                    )

                    OutlinedTextField(
                        value = draft.description,
                        onValueChange = { draft = draft.copy(description = it) },
                        label = { Text("Description") },
                        placeholder = { Text("Add context, notes, or acceptance criteria…") },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    voiceTarget = TaskVoiceTarget.DESCRIPTION
                                    launchVoiceInput()
                                },
                                modifier = Modifier.testTag("task_editor_description_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = strings.voiceInput,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        minLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_editor_description_input")
                    )

                    // Voice Input Language selector (ar-MA / fr-FR / en-US)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        VoiceInputLanguage.entries.forEach { lang ->
                            val selected = voiceInputLanguage == lang
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectVoiceInputLanguage(lang) },
                                label = { Text("${lang.nativeLabel} (${lang.localeTag})") },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Outlined.Language,
                                            contentDescription = strings.voiceInputLanguageLabel,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag(
                                    "task_editor_voice_lang_${lang.localeTag.lowercase().replace('-', '_')}"
                                )
                            )
                        }
                    }

                    // Due Date & Time section
                    Text(
                        text = "SCHEDULE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val today = CalendarDate.today().toEpochDay()
                        FilterChip(
                            selected = draft.dueDateEpochDay == today,
                            onClick = {
                                draft = draft.copy(
                                    dueDateEpochDay = today,
                                    repeatAnchorDay = if (draft.repeat == TaskRepeat.MONTHLY) {
                                        CalendarDate.fromEpochDay(today).day
                                    } else {
                                        null
                                    }
                                )
                            },
                            label = { Text("Today") }
                        )
                        FilterChip(
                            selected = draft.dueDateEpochDay == today + 1,
                            onClick = {
                                draft = draft.copy(
                                    dueDateEpochDay = today + 1,
                                    repeatAnchorDay = if (draft.repeat == TaskRepeat.MONTHLY) {
                                        CalendarDate.fromEpochDay(today + 1).day
                                    } else {
                                        null
                                    }
                                )
                            },
                            label = { Text("Tomorrow") }
                        )
                        FilterChip(
                            selected = draft.dueDateEpochDay != null && draft.dueDateEpochDay != today && draft.dueDateEpochDay != today + 1,
                            onClick = { showDatePicker = true },
                            label = {
                                Text(
                                    draft.dueDateEpochDay?.let { CalendarDate.fromEpochDay(it).formatMedium() }
                                        ?: "Pick date"
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("task_editor_pick_date_chip")
                        )
                        FilterChip(
                            selected = draft.dueTimeMinutes != null,
                            onClick = { showTimePicker = true },
                            label = {
                                Text(
                                    draft.dueTimeMinutes?.let { CalendarDate.formatTimeMinutes(it) } ?: "Add time"
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("task_editor_pick_time_chip")
                        )
                    }

                    // Repeat section (requires a due date)
                    Text(
                        text = strings.repeatHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val hasDueDate = draft.dueDateEpochDay != null
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TaskRepeat.entries.forEach { repeatOption ->
                            val isSelected = if (hasDueDate) {
                                draft.repeat == repeatOption
                            } else {
                                repeatOption == TaskRepeat.NONE
                            }
                            val isEnabled = repeatOption == TaskRepeat.NONE || hasDueDate
                            FilterChip(
                                selected = isSelected,
                                enabled = isEnabled,
                                onClick = {
                                    val anchorDay = if (repeatOption == TaskRepeat.MONTHLY) {
                                        draft.dueDateEpochDay?.let { CalendarDate.fromEpochDay(it).day }
                                    } else {
                                        null
                                    }
                                    draft = draft.copy(
                                        repeat = repeatOption,
                                        repeatAnchorDay = anchorDay
                                    )
                                },
                                label = { Text(strings.repeatLabel(repeatOption)) },
                                leadingIcon = if (repeatOption != TaskRepeat.NONE) {
                                    {
                                        Icon(
                                            imageVector = Icons.Outlined.Repeat,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier.testTag("task_repeat_${repeatOption.key}")
                            )
                        }
                    }
                    if (!hasDueDate) {
                        Text(
                            text = strings.repeatRequiresDueDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Priority section
                    Text(
                        text = "PRIORITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskPriority.entries.forEach { priority ->
                            val palette = extras.priorityPalette(priority)
                            FilterChip(
                                selected = draft.priority == priority,
                                onClick = { draft = draft.copy(priority = priority) },
                                label = { Text(priority.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Flag,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.container,
                                    selectedLabelColor = palette.content,
                                    selectedLeadingIconColor = palette.content
                                ),
                                modifier = Modifier.testTag("task_priority_${priority.key}")
                            )
                        }
                    }

                    // Category / Tag section
                    Text(
                        text = "CATEGORY / TAG",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draft.category,
                        onValueChange = { draft = draft.copy(category = it) },
                        placeholder = { Text("Category or tag") },
                        leadingIcon = {
                            Icon(Icons.Outlined.Label, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestedCategories.forEach { cat ->
                            FilterChip(
                                selected = draft.category.equals(cat, ignoreCase = true),
                                onClick = { draft = draft.copy(category = cat) },
                                label = { Text(cat) }
                            )
                        }
                    }

                    // Subtasks section
                    Text(
                        text = "SUBTASKS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        draft.subtasks.forEach { sub ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = sub.isCompleted,
                                        onCheckedChange = { checked ->
                                            draft = draft.copy(
                                                subtasks = draft.subtasks.map {
                                                    if (it.id == sub.id) it.copy(isCompleted = checked) else it
                                                }
                                            )
                                        }
                                    )
                                    Text(
                                        text = sub.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            draft = draft.copy(
                                                subtasks = draft.subtasks.filterNot { it.id == sub.id }
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove subtask",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newSubtaskTitle,
                                onValueChange = { newSubtaskTitle = it },
                                placeholder = { Text("Add a subtask…") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val cleaned = newSubtaskTitle.trim()
                                        if (cleaned.isNotEmpty()) {
                                            draft = draft.copy(subtasks = draft.subtasks + SubtaskItem(title = cleaned))
                                            newSubtaskTitle = ""
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("task_editor_subtask_input")
                            )
                            TextButton(
                                onClick = {
                                    val cleaned = newSubtaskTitle.trim()
                                    if (cleaned.isNotEmpty()) {
                                        draft = draft.copy(subtasks = draft.subtasks + SubtaskItem(title = cleaned))
                                        newSubtaskTitle = ""
                                    }
                                },
                                modifier = Modifier.testTag("task_editor_add_subtask_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = 16.dp)
            )
            }
        }
    }

    if (showDatePicker) {
        FolioDatePickerDialog(
            initialEpochDay = draft.dueDateEpochDay,
            onDateSelected = { selectedDay ->
                draft = draft.copy(
                    dueDateEpochDay = selectedDay,
                    repeatAnchorDay = if (draft.repeat == TaskRepeat.MONTHLY) {
                        CalendarDate.fromEpochDay(selectedDay).day
                    } else {
                        null
                    }
                )
            },
            onClear = {
                draft = draft.copy(
                    dueDateEpochDay = null,
                    dueTimeMinutes = null,
                    repeat = TaskRepeat.NONE,
                    repeatAnchorDay = null
                )
            },
            onDismiss = { showDatePicker = false }
        )
    }
    if (showTimePicker) {
        FolioTimePickerDialog(
            initialTimeMinutes = draft.dueTimeMinutes,
            onTimeSelected = { draft = draft.copy(dueTimeMinutes = it) },
            onClear = { draft = draft.copy(dueTimeMinutes = null) },
            onDismiss = { showTimePicker = false }
        )
    }
}

@Composable
fun QuickAddTaskDialog(
    date: CalendarDate,
    onSave: (TaskRecord) -> Unit,
    onMoreOptions: (TaskRecord) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var timeMinutes by remember { mutableStateOf<Int?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            SyncDialogSecureFlag()
            Column {
                Text("Add task", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = date.formatFullDayHeader(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("What needs to get done?") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_quick_add_title")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label) }
                        )
                    }
                }

                FilterChip(
                    selected = timeMinutes != null,
                    onClick = { showTimePicker = true },
                    label = {
                        Text(timeMinutes?.let { CalendarDate.formatTimeMinutes(it) } ?: "Add time (optional)")
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(
                            TaskRecord(
                                title = title.trim(),
                                dueDateEpochDay = date.toEpochDay(),
                                dueTimeMinutes = timeMinutes,
                                priority = priority
                            )
                        )
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("calendar_quick_add_save")
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        onMoreOptions(
                            TaskRecord(
                                title = title.trim(),
                                dueDateEpochDay = date.toEpochDay(),
                                dueTimeMinutes = timeMinutes,
                                priority = priority
                            )
                        )
                    }
                ) {
                    Text("More details")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )

    if (showTimePicker) {
        FolioTimePickerDialog(
            initialTimeMinutes = timeMinutes,
            onTimeSelected = { timeMinutes = it },
            onClear = { timeMinutes = null },
            onDismiss = { showTimePicker = false }
        )
    }
}
