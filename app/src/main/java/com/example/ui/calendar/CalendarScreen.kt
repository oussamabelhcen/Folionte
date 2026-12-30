package com.example.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CalendarEntry
import com.example.data.model.CalendarViewMode
import com.example.data.model.NoteRecord
import com.example.data.model.TaskRecord
import com.example.ui.FolioUiState
import com.example.ui.i18n.FolioStrings
import com.example.ui.theme.FolioThemeExtras
import com.example.util.CalendarDate

@Composable
fun CalendarScreen(
    uiState: FolioUiState,
    onSelectViewMode: (CalendarViewMode) -> Unit,
    onNavigateStep: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onDateClicked: (CalendarDate) -> Unit,
    onQuickAddForDate: (CalendarDate) -> Unit,
    onOpenTask: (TaskRecord) -> Unit,
    onToggleTaskComplete: (String) -> Unit,
    onOpenNote: (NoteRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = FolioStrings.current
    val entriesByDay = uiState.calendarEntriesByDay
    val today = CalendarDate.today()

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .fillMaxSize()
        ) {
            // View Switcher (Month / Week / Day) + Today pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    CalendarViewMode.entries.forEachIndexed { index, mode ->
                        val modeLabel = when (mode) {
                            CalendarViewMode.MONTH -> strings.month
                            CalendarViewMode.WEEK -> strings.week
                            CalendarViewMode.DAY -> strings.day
                        }
                        SegmentedButton(
                            selected = uiState.calendarViewMode == mode,
                            onClick = { onSelectViewMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = CalendarViewMode.entries.size
                            ),
                            modifier = Modifier.testTag("calendar_mode_${mode.name.lowercase()}")
                        ) {
                            Text(modeLabel, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilterChip(
                    selected = uiState.selectedDate == today,
                    onClick = onJumpToToday,
                    label = { Text(strings.today) },
                    modifier = Modifier.testTag("calendar_today_button")
                )
            }

            // Period navigation row
            val headerTitle = when (uiState.calendarViewMode) {
                CalendarViewMode.MONTH -> strings.formatMonthYear(uiState.focusedMonth)
                CalendarViewMode.WEEK -> {
                    val start = uiState.selectedDate.startOfWeekSunday()
                    val end = start.plusDays(6)
                    "${strings.formatShortDate(start)} – ${strings.formatShortDate(end)}, ${end.year}"
                }
                CalendarViewMode.DAY -> strings.formatFullDayHeader(uiState.selectedDate)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { onNavigateStep(-1) },
                    modifier = Modifier.testTag("calendar_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous"
                    )
                }

                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                IconButton(
                    onClick = { onNavigateStep(1) },
                    modifier = Modifier.testTag("calendar_next_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next"
                    )
                }
            }

            when (uiState.calendarViewMode) {
                CalendarViewMode.MONTH -> MonthCalendarView(
                    focusedMonth = uiState.focusedMonth,
                    selectedDate = uiState.selectedDate,
                    today = today,
                    entriesByDay = entriesByDay,
                    onDateClick = onDateClicked,
                    onQuickAddForDate = onQuickAddForDate,
                    onOpenTask = onOpenTask,
                    onToggleTaskComplete = onToggleTaskComplete,
                    onOpenNote = onOpenNote
                )

                CalendarViewMode.WEEK -> WeekCalendarView(
                    selectedDate = uiState.selectedDate,
                    today = today,
                    entriesByDay = entriesByDay,
                    onDateClick = onDateClicked,
                    onQuickAddForDate = onQuickAddForDate,
                    onOpenTask = onOpenTask,
                    onToggleTaskComplete = onToggleTaskComplete,
                    onOpenNote = onOpenNote
                )

                CalendarViewMode.DAY -> DayCalendarView(
                    selectedDate = uiState.selectedDate,
                    entries = entriesByDay[uiState.selectedDate.toEpochDay()].orEmpty(),
                    onQuickAdd = { onQuickAddForDate(uiState.selectedDate) },
                    onOpenTask = onOpenTask,
                    onToggleTaskComplete = onToggleTaskComplete,
                    onOpenNote = onOpenNote
                )
            }
        }
    }
}

@Composable
private fun MonthCalendarView(
    focusedMonth: CalendarDate,
    selectedDate: CalendarDate,
    today: CalendarDate,
    entriesByDay: Map<Long, List<CalendarEntry>>,
    onDateClick: (CalendarDate) -> Unit,
    onQuickAddForDate: (CalendarDate) -> Unit,
    onOpenTask: (TaskRecord) -> Unit,
    onToggleTaskComplete: (String) -> Unit,
    onOpenNote: (NoteRecord) -> Unit
) {
    val firstOfMonth = focusedMonth.firstDayOfMonth()
    val leadingBlanks = firstOfMonth.dayOfWeekSundayZero()
    val daysInMonth = firstOfMonth.daysInThisMonth()
    val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
    val gridStart = firstOfMonth.plusDays(-leadingBlanks.toLong())
    val selectedEntries = entriesByDay[selectedDate.toEpochDay()].orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "month_grid_card") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Weekday header
                    val strings = FolioStrings.current
                    Row(modifier = Modifier.fillMaxWidth()) {
                        strings.dayNamesSingle.forEach { dayLetter ->
                            Text(
                                text = dayLetter,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val weeks = totalCells / 7
                    for (week in 0 until weeks) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            for (dow in 0 until 7) {
                                val cellDate = gridStart.plusDays((week * 7 + dow).toLong())
                                val isCurrentMonth = cellDate.month == focusedMonth.month
                                val isToday = cellDate == today
                                val isSelected = cellDate == selectedDate
                                val dayEntries = entriesByDay[cellDate.toEpochDay()].orEmpty()

                                MonthDayCell(
                                    date = cellDate,
                                    isCurrentMonth = isCurrentMonth,
                                    isToday = isToday,
                                    isSelected = isSelected,
                                    entries = dayEntries,
                                    onClick = { onDateClick(cellDate) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Selected Day Agenda Header
        item(key = "selected_day_header") {
            val strings = FolioStrings.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = strings.formatFullDayHeader(selectedDate),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (selectedEntries.isEmpty()) {
                            strings.noItemsScheduled
                        } else {
                            "${selectedEntries.size}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { onQuickAddForDate(selectedDate) },
                    modifier = Modifier.testTag("calendar_selected_day_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.addTask)
                }
            }
        }

        if (selectedEntries.isEmpty()) {
            item(key = "empty_day_tip") {
                val strings = FolioStrings.current
                EmptyDayAgendaCard(
                    label = "${strings.noItemsScheduled} · ${strings.tapToAddTask} (${strings.formatShortDate(selectedDate)})"
                )
            }
        } else {
            items(selectedEntries, key = { it.id }) { entry ->
                CalendarEntryCard(
                    entry = entry,
                    onOpenTask = onOpenTask,
                    onToggleTaskComplete = onToggleTaskComplete,
                    onOpenNote = onOpenNote
                )
            }
        }
    }
}

@Composable
private fun MonthDayCell(
    date: CalendarDate,
    isCurrentMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    entries: List<CalendarEntry>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = FolioThemeExtras.colors
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        !isCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = modifier
            .aspectRatio(0.92f)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .then(
                if (isToday && !isSelected) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                } else Modifier
            )
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("calendar_day_${date.year}_${date.month}_${date.day}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = date.day.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
            color = textColor
        )

        if (entries.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                entries.take(3).forEach { entry ->
                    val dotColor = when {
                        isSelected -> MaterialTheme.colorScheme.onPrimary
                        entry is CalendarEntry.NoteEntry -> extras.noteBadgeContent
                        entry is CalendarEntry.TaskEntry -> extras.priorityPalette(entry.task.priority).content
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(5.dp))
        }
    }
}

@Composable
private fun WeekCalendarView(
    selectedDate: CalendarDate,
    today: CalendarDate,
    entriesByDay: Map<Long, List<CalendarEntry>>,
    onDateClick: (CalendarDate) -> Unit,
    onQuickAddForDate: (CalendarDate) -> Unit,
    onOpenTask: (TaskRecord) -> Unit,
    onToggleTaskComplete: (String) -> Unit,
    onOpenNote: (NoteRecord) -> Unit
) {
    val weekStart = selectedDate.startOfWeekSunday()
    val weekDays = List(7) { weekStart.plusDays(it.toLong()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Horizontal 7-day strip
        item(key = "week_strip") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    weekDays.forEach { day ->
                        val isSelected = day == selectedDate
                        val isToday = day == today
                        val count = entriesByDay[day.toEpochDay()]?.size ?: 0
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        isToday -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                )
                                .clickable { onDateClick(day) }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val strings = FolioStrings.current
                            Text(
                                text = strings.dayNamesShort[day.dayOfWeekSundayZero()],
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = day.day.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            count == 0 -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Day-by-day cards for the week
        weekDays.forEach { day ->
            val dayEntries = entriesByDay[day.toEpochDay()].orEmpty()
            item(key = "week_day_header_${day.toEpochDay()}") {
                val strings = FolioStrings.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${strings.dayNamesShort[day.dayOfWeekSundayZero()]}, ${strings.formatShortDate(day)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (day == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        if (day == today) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = strings.today.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    TextButton(onClick = { onQuickAddForDate(day) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(strings.add)
                    }
                }
            }

            if (dayEntries.isEmpty()) {
                item(key = "week_day_empty_${day.toEpochDay()}") {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            } else {
                items(dayEntries, key = { "w_${day.toEpochDay()}_${it.id}" }) { entry ->
                    CalendarEntryCard(
                        entry = entry,
                        onOpenTask = onOpenTask,
                        onToggleTaskComplete = onToggleTaskComplete,
                        onOpenNote = onOpenNote
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCalendarView(
    selectedDate: CalendarDate,
    entries: List<CalendarEntry>,
    onQuickAdd: () -> Unit,
    onOpenTask: (TaskRecord) -> Unit,
    onToggleTaskComplete: (String) -> Unit,
    onOpenNote: (NoteRecord) -> Unit
) {
    val allDayEntries = entries.filter { it.timeMinutes == null }
    val timedEntries = entries.filter { it.timeMinutes != null }.sortedBy { it.timeMinutes }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "day_add_banner") {
            Surface(
                onClick = onQuickAdd,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calendar_day_view_add_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    val strings = FolioStrings.current
                    Text(
                        text = "${strings.addTask} · ${strings.formatShortDate(selectedDate)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (entries.isEmpty()) {
            item(key = "day_empty") {
                val strings = FolioStrings.current
                EmptyDayAgendaCard(
                    label = "${strings.noItemsScheduled} (${strings.formatFullDayHeader(selectedDate)})"
                )
            }
        } else {
            if (allDayEntries.isNotEmpty()) {
                item(key = "day_all_day_header") {
                    Text(
                        text = "ALL DAY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                    )
                }
                items(allDayEntries, key = { "allday_${it.id}" }) { entry ->
                    CalendarEntryCard(
                        entry = entry,
                        onOpenTask = onOpenTask,
                        onToggleTaskComplete = onToggleTaskComplete,
                        onOpenNote = onOpenNote
                    )
                }
            }

            if (timedEntries.isNotEmpty()) {
                item(key = "day_timed_header") {
                    Text(
                        text = "TIMED SCHEDULE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                    )
                }
                items(timedEntries, key = { "timed_${it.id}" }) { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = CalendarDate.formatTimeMinutes(entry.timeMinutes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .width(68.dp)
                                .padding(top = 14.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            CalendarEntryCard(
                                entry = entry,
                                onOpenTask = onOpenTask,
                                onToggleTaskComplete = onToggleTaskComplete,
                                onOpenNote = onOpenNote
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarEntryCard(
    entry: CalendarEntry,
    onOpenTask: (TaskRecord) -> Unit,
    onToggleTaskComplete: (String) -> Unit,
    onOpenNote: (NoteRecord) -> Unit
) {
    val extras = FolioThemeExtras.colors

    when (entry) {
        is CalendarEntry.TaskEntry -> {
            val task = entry.task
            val palette = extras.priorityPalette(task.priority)
            Surface(
                onClick = { onOpenTask(task) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calendar_entry_task_${task.id}")
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = task.isCompleted,
                        onCheckedChange = { onToggleTaskComplete(task.id) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (task.isCompleted) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val strings = FolioStrings.current
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = palette.container
                            ) {
                                Text(
                                    text = strings.priorityLabel(task.priority),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.content,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            task.dueTimeMinutes?.let { mins ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = CalendarDate.formatTimeMinutes(mins),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (task.sourceNoteTitle != null) {
                                Text(
                                    text = "From ${task.sourceNoteTitle}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.noteBadgeContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        is CalendarEntry.NoteEntry -> {
            val note = entry.note
            Surface(
                onClick = { onOpenNote(note) },
                shape = RoundedCornerShape(16.dp),
                color = extras.noteFill(note.color),
                border = BorderStroke(1.dp, extras.noteBorder(note.color)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calendar_entry_note_${note.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extras.noteBadgeContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = "Dated note",
                                tint = extras.noteBadgeContent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    val strings = FolioStrings.current
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = note.title.ifBlank { strings.untitledNote },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.note} · ${note.folder}",
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.noteBadgeContent
                            )
                            note.dueTimeMinutes?.let { mins ->
                                Text(
                                    text = CalendarDate.formatTimeMinutes(mins),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDayAgendaCard(label: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.EventNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
