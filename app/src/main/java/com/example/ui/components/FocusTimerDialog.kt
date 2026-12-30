package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.FocusPhase
import com.example.data.model.FocusTimerState
import com.example.security.SyncDialogSecureFlag
import com.example.ui.i18n.FolioStrings
import com.example.ui.theme.MonoFontFamily

@Composable
fun FocusTimerDialog(
    state: FocusTimerState,
    onTogglePlayPause: () -> Unit,
    onReset: () -> Unit,
    onSelectPhase: (FocusPhase) -> Unit,
    onUpdateDurations: (workMinutes: Int, breakMinutes: Int) -> Unit,
    onMarkTaskComplete: () -> Unit,
    onMinimize: () -> Unit,
    onStopAndClose: () -> Unit
) {
    val strings = FolioStrings.current
    var showCustomize by remember { mutableStateOf(false) }

    val accentColor by animateColorAsState(
        targetValue = if (state.phase == FocusPhase.WORK) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.tertiary
        },
        label = "focusAccent"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val animatedProgress by animateFloatAsState(
        targetValue = state.progress,
        animationSpec = tween(durationMillis = 350),
        label = "focusRingProgress"
    )

    Dialog(
        onDismissRequest = onMinimize,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SyncDialogSecureFlag()
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("focus_timer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header: Linked Task + Minimize / Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = accentColor.copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (state.phase == FocusPhase.WORK) {
                                        Icons.Outlined.Timer
                                    } else {
                                        Icons.Outlined.Coffee
                                    },
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.focusMode,
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = state.linkedTaskTitle.ifBlank { strings.deepWorkSession },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onMinimize,
                            modifier = Modifier.testTag("focus_minimize_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureInPictureAlt,
                                contentDescription = "Minimize to floating mini-timer",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onStopAndClose,
                            modifier = Modifier.testTag("focus_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "End focus session",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Phase Switcher: Work vs Break
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    FocusPhase.entries.forEachIndexed { index, phase ->
                        SegmentedButton(
                            selected = state.phase == phase,
                            onClick = { onSelectPhase(phase) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = FocusPhase.entries.size
                            ),
                            icon = {
                                Icon(
                                    imageVector = if (phase == FocusPhase.WORK) {
                                        Icons.Outlined.SelfImprovement
                                    } else {
                                        Icons.Outlined.Coffee
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("focus_phase_${phase.name.lowercase()}")
                        ) {
                            val mins = if (phase == FocusPhase.WORK) state.workMinutes else state.breakMinutes
                            val phaseLabel = if (phase == FocusPhase.WORK) strings.focusPhaseWork else strings.focusPhaseBreak
                            Text("$phaseLabel ($mins ${strings.minUnit})")
                        }
                    }
                }

                // Circular Countdown Ring
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(216.dp)
                ) {
                    Canvas(modifier = Modifier.size(204.dp)) {
                        val strokePx = 12.dp.toPx()
                        val inset = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        val topLeft = Offset(inset, inset)

                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )

                        drawArc(
                            color = accentColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.formattedCountdown(),
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 44.sp,
                            letterSpacing = (-1).sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("focus_countdown_text")
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when {
                                state.isRunning && state.phase == FocusPhase.WORK -> strings.stayInFlow
                                state.isRunning && state.phase == FocusPhase.BREAK -> strings.rechargeStretch
                                state.remainingSeconds == 0 -> strings.sessionComplete
                                else -> strings.paused
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.completedSessions > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accentColor.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "${state.completedSessions} ${strings.roundsDone}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // Primary Action Row: Reset | Start/Pause | Customize
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onReset,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("focus_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Reset timer"
                        )
                    }

                    Button(
                        onClick = onTogglePlayPause,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .weight(1f)
                            .testTag("focus_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.isRunning) strings.pause else strings.start,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    FilledTonalIconButton(
                        onClick = { showCustomize = !showCustomize },
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("focus_customize_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = strings.customizeDurations,
                            tint = if (showCustomize) accentColor else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                // Expandable Custom Duration Controls
                if (showCustomize) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.customizeDurations,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            DurationStepperRow(
                                label = strings.focusWork,
                                minutes = state.workMinutes,
                                onDecrement = {
                                    onUpdateDurations((state.workMinutes - 5).coerceAtLeast(1), state.breakMinutes)
                                },
                                onIncrement = {
                                    onUpdateDurations((state.workMinutes + 5).coerceAtMost(120), state.breakMinutes)
                                }
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(15, 25, 45, 50).forEach { preset ->
                                    FilterChip(
                                        selected = state.workMinutes == preset,
                                        onClick = { onUpdateDurations(preset, state.breakMinutes) },
                                        label = { Text("$preset ${strings.minUnit}") }
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                            DurationStepperRow(
                                label = strings.shortBreak,
                                minutes = state.breakMinutes,
                                onDecrement = {
                                    onUpdateDurations(state.workMinutes, (state.breakMinutes - 1).coerceAtLeast(1))
                                },
                                onIncrement = {
                                    onUpdateDurations(state.workMinutes, (state.breakMinutes + 1).coerceAtMost(60))
                                }
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(5, 10, 15).forEach { preset ->
                                    FilterChip(
                                        selected = state.breakMinutes == preset,
                                        onClick = { onUpdateDurations(state.workMinutes, preset) },
                                        label = { Text("$preset ${strings.minUnit}") }
                                    )
                                }
                            }
                        }
                    }
                }

                // Mark Linked Task Complete action
                if (state.linkedTaskId != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    if (state.linkedTaskCompleted) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.taskMarkedComplete,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onMarkTaskComplete,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("focus_mark_complete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.markTaskComplete)
                        }
                    }
                }

                // Tip footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.minimizeTip,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onMinimize) {
                        Text(strings.miniTimer)
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationStepperRow(
    label: String,
    minutes: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onDecrement) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label duration")
            }
            val strings = FolioStrings.current
            Text(
                text = "$minutes ${strings.minUnit}",
                fontFamily = MonoFontFamily,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(onClick = onIncrement) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label duration")
            }
        }
    }
}

/**
 * Compact floating mini-timer pill displayed in the bottom-right corner
 * whenever a Focus session is active and the full timer panel is minimized.
 */
@Composable
fun FocusMiniTimerPill(
    state: FocusTimerState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (state.phase == FocusPhase.WORK) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    val pulseTransition = rememberInfiniteTransition(label = "miniTimerPulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "miniDotAlpha"
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 10.dp,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onExpand)
            .testTag("focus_mini_timer_pill")
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .alpha(if (state.isRunning) dotAlpha else 0.55f)
                    .clip(CircleShape)
                    .background(accent)
            )

            Column(modifier = Modifier.widthIn(max = 148.dp)) {
                Text(
                    text = state.formattedCountdown(),
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.inverseOnSurface
                )
                Text(
                    text = state.linkedTaskTitle.ifBlank { state.phase.label },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.testTag("focus_mini_play_pause")
            ) {
                Icon(
                    imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isRunning) "Pause focus timer" else "Resume focus timer",
                    tint = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        }
    }
}
