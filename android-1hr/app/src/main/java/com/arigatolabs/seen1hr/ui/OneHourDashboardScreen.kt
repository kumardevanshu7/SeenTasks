package com.arigatolabs.seen1hr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arigatolabs.seen1hr.data.OneHourFlow
import com.arigatolabs.seen1hr.data.OneHourRepository
import com.arigatolabs.seen1hr.data.OneHourStep
import com.arigatolabs.seen1hr.data.PairedSession
import com.arigatolabs.seen1hr.data.TimerUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun formatCarriedBadge(carriedDate: String, todayKey: String): String {
    return try {
        val yesterday = LocalDate.parse(todayKey).minusDays(1).toString()
        if (carriedDate == yesterday) {
            "Shifted · Yesterday"
        } else {
            val formatted = LocalDate.parse(carriedDate).format(DateTimeFormatter.ofPattern("MMM d"))
            "Shifted · $formatted"
        }
    } catch (_: Exception) {
        "Shifted · $carriedDate"
    }
}

@Composable
fun OneHourDashboardScreen(
    session: PairedSession,
    flow: OneHourFlow?,
    todayKey: String,
    timer: TimerUiState,
    syncError: String?,
    onAddTask: (String) -> Unit,
    onToggleTask: (OneHourStep) -> Unit,
    onDeleteTask: (OneHourStep) -> Unit,
    onRemoveSuggestion: (String) -> Unit,
    onClearTodaySteps: () -> Unit,
    onStartTaskTimer: (OneHourStep) -> Unit,
    onDialMinutesChange: (Int) -> Unit,
    onDialLockedAttempt: () -> Unit,
    onTimerStartOrResume: () -> Unit,
    onTimerPause: () -> Unit,
    onTimerReset: () -> Unit,
    onTimerExtendMinutes: (Int) -> Unit,
    onTimerCompleteAndLog: () -> Unit,
) {
    var draftTask by remember { mutableStateOf("") }
    var showFreshDialog by remember { mutableStateOf(false) }

    val activeSteps = remember(flow, todayKey) {
        if (flow == null) emptyList() else OneHourRepository.activeStepsToday(flow, todayKey)
    }
    val doneCount = activeSteps.count { it.done }
    val totalCount = activeSteps.size

    val activeTitlesLower = remember(activeSteps) {
        activeSteps.map { it.title.trim().lowercase() }.toSet()
    }
    val suggestionChips = remember(flow, activeTitlesLower) {
        (flow?.taskBank ?: emptyList()).filter { it.trim().lowercase() !in activeTitlesLower }
    }

    val submitDraft = {
        val clean = draftTask.trim()
        if (clean.isNotEmpty()) {
            onAddTask(clean)
            draftTask = ""
        }
    }

    val showSkeleton = flow == null
    val shimmerBrush = rememberSeenShimmerBrush()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SeenColors.Canvas)
            .imePadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!syncError.isNullOrBlank()) {
            item {
                Surface(
                    color = SeenColors.ErrorBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = syncError,
                        fontSize = 12.sp,
                        color = SeenColors.Error,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        // 1. Calm Focus Timer Hero
        item {
            if (showSkeleton && !timer.running) {
                TimerSkeletonCard(shimmerBrush)
            } else {
                TimerDialCard(
                    timer = timer,
                    onDialMinutesChange = onDialMinutesChange,
                    onDialLockedAttempt = onDialLockedAttempt,
                    onStartOrResume = onTimerStartOrResume,
                    onPause = onTimerPause,
                    onReset = onTimerReset,
                    onExtendMinutes = onTimerExtendMinutes,
                    onCompleteAndLog = onTimerCompleteAndLog,
                )
            }
        }

        // 2. Crisp Add Input + Single-Line Suggestions
        item {
            if (showSkeleton) {
                AddTaskSkeletonCard(shimmerBrush)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = Color.White,
                        border = BorderStroke(0.8.dp, SeenColors.Hairline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (draftTask.isEmpty()) {
                                    Text(
                                        text = "Add a 1-hour focus task…",
                                        fontSize = 14.sp,
                                        color = SeenColors.Muted,
                                    )
                                }
                                BasicTextField(
                                    value = draftTask,
                                    onValueChange = { draftTask = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 14.sp,
                                        color = SeenColors.Ink,
                                    ),
                                    cursorBrush = SolidColor(SeenColors.Primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { submitDraft() }),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            val canAdd = draftTask.trim().isNotEmpty()
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (canAdd) SeenColors.Primary else SeenColors.SurfaceCard)
                                    .clickable(enabled = canAdd) { submitDraft() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add task",
                                    tint = if (canAdd) Color.White else SeenColors.Muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    if (suggestionChips.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(suggestionChips, key = { it }) { title ->
                                Surface(
                                    color = SeenColors.SurfaceSoft,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .clickable { onAddTask(title) }
                                                .padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                                        ) {
                                            Text(
                                                text = "+ $title",
                                                fontSize = 12.sp,
                                                color = SeenColors.Body,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .clickable { onRemoveSuggestion(title) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove suggestion",
                                                tint = SeenColors.Muted,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Clean Grouped Today's Queue Sheet
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (showSkeleton) "Today's Queue" else "Today's Queue · $doneCount/$totalCount",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeenColors.Ink,
                    )
                    if (!showSkeleton && activeSteps.isNotEmpty()) {
                        Text(
                            text = "Clear all",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showFreshDialog = true }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                if (showSkeleton) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(3) { TaskRowSkeletonCard(shimmerBrush) }
                    }
                } else if (activeSteps.isEmpty()) {
                    Surface(
                        color = SeenColors.SurfaceSoft,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No tasks queued for today. Add one above or pick a suggestion.",
                            fontSize = 13.sp,
                            color = SeenColors.Muted,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                } else {
                    Surface(
                        color = Color.White,
                        border = BorderStroke(0.8.dp, SeenColors.Hairline),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val carriedStepsCount = activeSteps.count {
                            OneHourRepository.carriedDateFor(it, todayKey) != null
                        }
                        Column {
                            if (carriedStepsCount > 0) {
                                Surface(
                                    color = Color(0xFFFFF8ED),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "↳ $carriedStepsCount unfinished ${if (carriedStepsCount == 1) "task" else "tasks"} shifted from yesterday · progress kept",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF9A3412),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                                HorizontalDivider(
                                    color = Color(0xFFFDE68A),
                                    thickness = 0.7.dp,
                                )
                            }
                            activeSteps.forEachIndexed { idx, step ->
                                val isCurrentTask = timer.taskId == step.id
                                val isRunningHere = isCurrentTask && timer.running
                                val pausedInfo = if (
                                    isCurrentTask &&
                                    (timer.paused || (!timer.running && (timer.active || timer.secondsLeft < timer.durationSeconds)))
                                ) {
                                    timer.secondsLeft
                                } else {
                                    timer.pausedTasks[step.id]?.secondsLeft
                                }

                                MinimalTaskRow(
                                    step = step,
                                    todayKey = todayKey,
                                    isRunningHere = isRunningHere,
                                    extendedMinutesHere = if (isCurrentTask) timer.extendedMinutes else 0,
                                    runningSecondsLeft = if (isRunningHere) timer.secondsLeft else null,
                                    pausedSecondsLeft = if (!isRunningHere) pausedInfo else null,
                                    onToggleDone = { onToggleTask(step) },
                                    onTimerAction = {
                                        if (isRunningHere) onTimerPause() else onStartTaskTimer(step)
                                    },
                                    onDelete = { onDeleteTask(step) },
                                )
                                if (idx < activeSteps.lastIndex) {
                                    HorizontalDivider(
                                        color = SeenColors.Hairline.copy(alpha = 0.7f),
                                        thickness = 0.7.dp,
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Whisper-quiet Studio Footer
        item {
            Spacer(modifier = Modifier.height(4.dp))
            ArigatoFooterCard(siteUrl = session.siteUrl)
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showFreshDialog) {
        AlertDialog(
            onDismissRequest = { showFreshDialog = false },
            title = { Text("Clear today's queue?") },
            text = { Text("Removes today's tasks while keeping every title saved in your suggestions.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFreshDialog = false
                        onClearTodaySteps()
                    }
                ) {
                    Text("Clear", color = SeenColors.PrimaryActive)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFreshDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun MinimalTaskRow(
    step: OneHourStep,
    todayKey: String,
    isRunningHere: Boolean,
    extendedMinutesHere: Int,
    runningSecondsLeft: Int?,
    pausedSecondsLeft: Int?,
    onToggleDone: () -> Unit,
    onTimerAction: () -> Unit,
    onDelete: () -> Unit,
) {
    val isExtendedActive = isRunningHere && extendedMinutesHere > 0
    val carriedDate = OneHourRepository.carriedDateFor(step, todayKey)
    val shiftedLabel = if (!step.done && carriedDate != null) {
        formatCarriedBadge(carriedDate, todayKey)
    } else {
        null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isRunningHere) Color(0xFFFFFBF7) else Color.Transparent)
            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (step.done) SeenColors.Success else SeenColors.SurfaceSoft)
                .clickable(onClick = onToggleDone),
            contentAlignment = Alignment.Center,
        ) {
            if (step.done) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Done",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onToggleDone),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = step.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (step.done && !isExtendedActive) SeenColors.Muted else SeenColors.Ink,
                textDecoration = if (step.done && !isExtendedActive) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subText = when {
                isExtendedActive -> "Extended mode · +${extendedMinutesHere}m"
                isRunningHere -> "Running"
                pausedSecondsLeft != null -> "Paused · ${formatSecondsMmSs(pausedSecondsLeft)}"
                step.done -> "Done"
                else -> null
            }
            if (subText != null || shiftedLabel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (subText != null) {
                        Text(
                            text = subText,
                            fontSize = 11.sp,
                            color = when {
                                isExtendedActive -> Color(0xFFB45309)
                                isRunningHere -> SeenColors.PrimaryActive
                                else -> SeenColors.Muted
                            },
                        )
                    }
                    if (shiftedLabel != null) {
                        Surface(
                            color = Color(0xFFFFF3E0),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = shiftedLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }

        if (!step.done || isRunningHere) {
            Surface(
                color = when {
                    isExtendedActive -> Color(0xFFFFEDD5)
                    isRunningHere -> Color(0xFFFFEFE7)
                    pausedSecondsLeft != null -> SeenColors.SurfaceSoft
                    else -> SeenColors.SurfaceSoft
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onTimerAction),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isRunningHere || pausedSecondsLeft != null) {
                        Icon(
                            imageVector = if (isRunningHere) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = if (isExtendedActive) Color(0xFFB45309) else SeenColors.PrimaryActive,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = when {
                            isExtendedActive && runningSecondsLeft != null -> formatSecondsMmSs(runningSecondsLeft)
                            runningSecondsLeft != null -> formatSecondsMmSs(runningSecondsLeft)
                            pausedSecondsLeft != null -> formatSecondsMmSs(pausedSecondsLeft)
                            else -> "Start"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            isExtendedActive -> Color(0xFF9A3412)
                            isRunningHere -> SeenColors.PrimaryActive
                            else -> SeenColors.Ink
                        },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Delete task",
                tint = SeenColors.Muted.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
