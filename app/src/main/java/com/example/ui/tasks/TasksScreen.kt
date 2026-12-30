package com.example.ui.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.TaskFilter
import com.example.data.model.TaskRecord
import com.example.data.model.TaskRepeat
import com.example.ui.FolioUiState
import com.example.ui.i18n.FolioStrings
import com.example.ui.theme.FolioThemeExtras
import com.example.util.CalendarDate

@Composable
fun TasksScreen(
    uiState: FolioUiState,
    onSelectFilter: (TaskFilter) -> Unit,
    onOpenTask: (TaskRecord) -> Unit,
    onNewTask: () -> Unit,
    onToggleTaskComplete: (String) -> Unit,
    onToggleSubtask: (String, String) -> Unit,
    onOpenSourceNote: (String) -> Unit,
    onStartFocusTask: (TaskRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = FolioStrings.current
    val todayEpoch = CalendarDate.today().toEpochDay()
    val counts = mapOf(
        TaskFilter.ALL to uiState.allTasks.size,
        TaskFilter.TODAY to uiState.allTasks.count { !it.isCompleted && it.dueDateEpochDay == todayEpoch },
        TaskFilter.UPCOMING to uiState.allTasks.count { !it.isCompleted && it.dueDateEpochDay != null && it.dueDateEpochDay > todayEpoch },
        TaskFilter.COMPLETED to uiState.allTasks.count { it.isCompleted }
    )

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
        ) {
            // Compact metrics summary
            val openCount = uiState.allTasks.count { !it.isCompleted }
            val completedCount = uiState.allTasks.count { it.isCompleted }
            val syncedCount = uiState.allTasks.count { it.sourceNoteId != null }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TaskMetricTile(
                    label = strings.open,
                    value = openCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                TaskMetricTile(
                    label = strings.completed,
                    value = completedCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                TaskMetricTile(
                    label = strings.fromNotes,
                    value = syncedCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            // Filter Pills: All, Today, Upcoming, Completed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskFilter.entries.forEach { filter ->
                    val count = counts[filter] ?: 0
                    val filterText = strings.filterLabel(filter)
                    FilterChip(
                        selected = uiState.taskFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = {
                            Text(if (count > 0) "$filterText ($count)" else filterText)
                        },
                        modifier = Modifier.testTag("task_filter_${filter.name.lowercase()}")
                    )
                }
            }

            val tasks = uiState.filteredTasks
            if (tasks.isEmpty()) {
                TasksEmptyState(
                    filter = uiState.taskFilter,
                    onNewTask = onNewTask
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("tasks_list"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(tasks, key = { it.id }) { task ->
                        TaskItemCard(
                            task = task,
                            todayEpoch = todayEpoch,
                            isCurrentlyFocused = uiState.focusTimer.linkedTaskId == task.id,
                            onClick = { onOpenTask(task) },
                            onToggleComplete = { onToggleTaskComplete(task.id) },
                            onToggleSubtask = { subId -> onToggleSubtask(task.id, subId) },
                            onOpenSourceNote = {
                                task.sourceNoteId?.let(onOpenSourceNote)
                            },
                            onStartFocus = { onStartFocusTask(task) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskItemCard(
    task: TaskRecord,
    todayEpoch: Long,
    isCurrentlyFocused: Boolean,
    onClick: () -> Unit,
    onToggleComplete: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onOpenSourceNote: () -> Unit,
    onStartFocus: () -> Unit
) {
    val strings = FolioStrings.current
    val extras = FolioThemeExtras.colors
    val priorityPalette = extras.priorityPalette(task.priority)
    val isOverdue = !task.isCompleted && task.dueDateEpochDay != null && task.dueDateEpochDay < todayEpoch

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isCurrentlyFocused) 1.5.dp else 1.dp,
            color = when {
                isCurrentlyFocused -> MaterialTheme.colorScheme.primary
                isOverdue -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}")
    ) {
        Column(modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Checkbox(
                    checked = task.isCompleted,
                    onCheckedChange = { onToggleComplete() },
                    modifier = Modifier.testTag("task_checkbox_${task.id}")
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 10.dp)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (task.isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )

                    if (task.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = task.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Badges row: Priority, Due Date/Time, Category, and Source Note link badge
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Priority badge
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = priorityPalette.container
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Flag,
                                    contentDescription = strings.priorityLabel(task.priority),
                                    tint = priorityPalette.content,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = strings.priorityLabel(task.priority),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = priorityPalette.content
                                )
                            }
                        }

                        // Due date & time badge
                        task.dueDateEpochDay?.let { epochDay ->
                            val dateLabel = strings.formatRelativeDate(epochDay)
                            val timeLabel = CalendarDate.formatTimeMinutes(task.dueTimeMinutes)
                            val combined = if (timeLabel.isNotEmpty()) "$dateLabel · $timeLabel" else dateLabel
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isOverdue -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                    epochDay == todayEpoch -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (timeLabel.isNotEmpty()) Icons.Outlined.Schedule else Icons.Outlined.Event,
                                        contentDescription = "Due date",
                                        tint = when {
                                            isOverdue -> MaterialTheme.colorScheme.error
                                            epochDay == todayEpoch -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = combined,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            isOverdue -> MaterialTheme.colorScheme.error
                                            epochDay == todayEpoch -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }

                        // Repeat badge
                        if (task.repeat != TaskRepeat.NONE) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Repeat,
                                        contentDescription = strings.repeatLabel(task.repeat),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = strings.repeatLabel(task.repeat),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        // Category badge
                        if (task.category.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Label,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = task.category,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Source Note Link Badge (Unified Notes <-> Tasks Sync)
                        if (task.sourceNoteId != null) {
                            Surface(
                                onClick = onOpenSourceNote,
                                shape = RoundedCornerShape(8.dp),
                                color = extras.noteBadgeContainer,
                                modifier = Modifier.testTag("task_source_note_badge_${task.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = "Open source note",
                                        tint = extras.noteBadgeContent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "${strings.note}: ${task.sourceNoteTitle ?: strings.notes}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extras.noteBadgeContent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Interactive Subtasks list
                    if (task.subtasks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val doneSubs = task.subtasks.count { it.isCompleted }
                        Text(
                            text = "${strings.subtasksLabel} · $doneSubs/${task.subtasks.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            task.subtasks.forEach { sub ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onToggleSubtask(sub.id) }
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (sub.isCompleted) {
                                            Icons.Outlined.CheckBox
                                        } else {
                                            Icons.Outlined.CheckBoxOutlineBlank
                                        },
                                        contentDescription = if (sub.isCompleted) "Subtask done" else "Subtask pending",
                                        tint = if (sub.isCompleted) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = sub.title,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (sub.isCompleted) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Focus Mode (Pomodoro) Play button
                IconButton(
                    onClick = onStartFocus,
                    modifier = Modifier.testTag("task_focus_${task.id}")
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrentlyFocused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Start Focus Mode for ${task.title}",
                                tint = if (isCurrentlyFocused) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksEmptyState(
    filter: TaskFilter,
    onNewTask: () -> Unit
) {
    val strings = FolioStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.TaskAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = when (filter) {
                        TaskFilter.ALL -> strings.taskListClear
                        TaskFilter.TODAY -> strings.nothingDueToday
                        TaskFilter.UPCOMING -> strings.noUpcomingTasks
                        TaskFilter.COMPLETED -> strings.noCompletedTasks
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.emptyTasksHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (filter != TaskFilter.COMPLETED) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onNewTask,
                        modifier = Modifier.testTag("empty_new_task_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.createTask)
                    }
                }
            }
        }
    }
}
