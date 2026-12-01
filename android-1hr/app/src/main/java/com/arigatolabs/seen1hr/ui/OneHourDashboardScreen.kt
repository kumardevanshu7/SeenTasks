package com.arigatolabs.seen1hr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arigatolabs.seen1hr.data.FocusSessionRecord
import com.arigatolabs.seen1hr.data.OneHourFlow
import com.arigatolabs.seen1hr.data.OneHourRepository
import com.arigatolabs.seen1hr.data.OneHourStep
import com.arigatolabs.seen1hr.data.PairedSession
import com.arigatolabs.seen1hr.data.TimerUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OneHourDashboardScreen(
    session: PairedSession,
    flow: OneHourFlow?,
    todayKey: String,
    sessions: List<FocusSessionRecord>,
    timer: TimerUiState,
    isSyncing: Boolean,
    isOfflineWaiting: Boolean,
    syncError: String?,
    lastSyncedLabel: String,
    appVersionLabel: String,
    hasUpdateAvailable: Boolean,
    onCheckUpdate: () -> Unit,
    onRefreshSync: () -> Unit,
    onUnlinkDevice: () -> Unit,
    onAddTask: (String) -> Unit,
    onToggleTask: (OneHourStep) -> Unit,
    onDeleteTask: (OneHourStep) -> Unit,
    onRemoveSuggestion: (String) -> Unit,
    onClearTodaySteps: () -> Unit,
    onStartTaskTimer: (OneHourStep) -> Unit,
    onDialMinutesChange: (Int) -> Unit,
    onTimerStartOrResume: () -> Unit,
    onTimerPause: () -> Unit,
    onTimerReset: () -> Unit,
    onTimerAdd10Min: () -> Unit,
    onTimerCompleteAndLog: () -> Unit,
) {
    var draftTask by remember { mutableStateOf("") }
    var showUnlinkDialog by remember { mutableStateOf(false) }
    var showFreshDialog by remember { mutableStateOf(false) }

    val activeSteps = remember(flow, todayKey) {
        if (flow == null) emptyList() else OneHourRepository.activeStepsToday(flow, todayKey)
    }
    val doneCount = activeSteps.count { it.done }
    val totalCount = activeSteps.size
    val pct = if (totalCount == 0) 0 else (doneCount * 100) / totalCount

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
    val showSyncingState = isSyncing || isOfflineWaiting || showSkeleton
    val badgeBg = when {
        syncError != null -> SeenColors.ErrorBg
        showSyncingState -> Color(0xFFFFF5E8)
        else -> SeenColors.SuccessBg
    }
    val badgeDot = when {
        syncError != null -> SeenColors.Error
        showSyncingState -> SeenColors.Amber
        else -> SeenColors.Success
    }
    val badgeText = when {
        syncError != null -> "Sync issue"
        isOfflineWaiting -> "Connecting…"
        isSyncing || showSkeleton -> "Syncing…"
        else -> lastSyncedLabel
    }
    val badgeTextColor = when {
        syncError != null -> SeenColors.Error
        showSyncingState -> Color(0xFF9A5518)
        else -> SeenColors.SuccessText
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SeenColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Top App Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Seen 1hr",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Serif,
                            color = SeenColors.Ink,
                        )
                        Surface(
                            color = badgeBg,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(badgeDot)
                                )
                                Text(
                                    text = badgeText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeTextColor,
                                )
                            }
                        }
                    }
                    Text(
                        text = session.email.ifBlank { session.displayName.ifBlank { "Firebase Paired" } },
                        fontSize = 12.sp,
                        color = SeenColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCheckUpdate) {
                        Box {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = "Check app updates ($appVersionLabel)",
                                tint = if (hasUpdateAvailable) SeenColors.PrimaryActive else SeenColors.Muted,
                            )
                            if (hasUpdateAvailable) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(SeenColors.Primary)
                                )
                            }
                        }
                    }
                    IconButton(onClick = onRefreshSync) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh sync",
                            tint = SeenColors.Ink,
                        )
                    }
                    IconButton(onClick = { showUnlinkDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = "Unlink QR account",
                            tint = SeenColors.Muted,
                        )
                    }
                }
            }
        }

        if (showSyncingState) {
            item {
                LinearProgressIndicator(
                    color = SeenColors.Primary,
                    trackColor = SeenColors.Hairline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp)),
                )
            }
        }

        if (!syncError.isNullOrBlank()) {
            item {
                Surface(
                    color = SeenColors.ErrorBg,
                    border = BorderStroke(1.dp, Color(0xFFF2BCBC)),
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

        // Progress Overview (Skeleton while initial sync completes)
        item {
            if (showSkeleton) {
                ProgressSkeletonCard(shimmerBrush)
            } else {
                Surface(
                    color = SeenColors.SurfaceSoft,
                    border = BorderStroke(1.dp, SeenColors.Hairline),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "1 Hr Work · $todayKey",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.Ink,
                            )
                            Text(
                                text = "$doneCount/$totalCount ($pct%)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (totalCount > 0 && doneCount == totalCount) SeenColors.SuccessText else SeenColors.PrimaryActive,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat() },
                            color = if (totalCount > 0 && doneCount == totalCount) SeenColors.Success else SeenColors.Primary,
                            trackColor = SeenColors.SurfaceStrong,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp)),
                        )
                    }
                }
            }
        }

        // Interactive Circular Focus Timer
        item {
            if (showSkeleton && !timer.running) {
                TimerSkeletonCard(shimmerBrush)
            } else {
                TimerDialCard(
                    timer = timer,
                    onDialMinutesChange = onDialMinutesChange,
                    onStartOrResume = onTimerStartOrResume,
                    onPause = onTimerPause,
                    onReset = onTimerReset,
                    onAdd10Min = onTimerAdd10Min,
                    onCompleteAndLog = onTimerCompleteAndLog,
                )
            }
        }

        // Add 1-Hour Work Task Box + Start Fresh
        item {
            if (showSkeleton) {
                AddTaskSkeletonCard(shimmerBrush)
            } else {
                Surface(
                color = SeenColors.SurfaceSoft,
                border = BorderStroke(1.dp, SeenColors.Hairline),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draftTask,
                            onValueChange = { draftTask = it },
                            placeholder = { Text("Add a 1-hour focus task...") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitDraft() }),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = submitDraft,
                            enabled = draftTask.trim().isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(" Add")
                        }
                    }

                    if (suggestionChips.isNotEmpty() || activeSteps.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Previous 1-hour tasks (tap to add)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = SeenColors.Muted,
                            )
                            if (activeSteps.isNotEmpty()) {
                                TextButton(
                                    onClick = { showFreshDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text(" Start fresh", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (suggestionChips.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            suggestionChips.forEach { title ->
                                Surface(
                                    color = SeenColors.Canvas,
                                    border = BorderStroke(1.dp, SeenColors.Hairline),
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable { onAddTask(title) }
                                            .padding(start = 11.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    ) {
                                        Text(
                                            text = "+ $title",
                                            fontSize = 12.sp,
                                            color = SeenColors.Ink,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove suggestion",
                                            tint = SeenColors.Muted,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onRemoveSuggestion(title) },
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

        // Today's 1-Hr Task Queue Header
        item {
            Text(
                text = if (showSkeleton) "TODAY'S 1-HR QUEUE" else "TODAY'S 1-HR QUEUE (${activeSteps.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = SeenColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        if (showSkeleton) {
            items(3) {
                TaskRowSkeletonCard(shimmerBrush)
            }
        } else if (activeSteps.isEmpty()) {
            item {
                Surface(
                    color = SeenColors.SurfaceSoft,
                    border = BorderStroke(1.dp, SeenColors.Hairline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No 1-hour tasks queued for today yet. Add one above or pick from your previous chips — anything you add syncs straight to SeenTasks desktop.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = SeenColors.Muted,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(activeSteps, key = { it.id }) { step ->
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

                OneHourTaskRowCard(
                    step = step,
                    isRunningHere = isRunningHere,
                    runningSecondsLeft = if (isRunningHere) timer.secondsLeft else null,
                    pausedSecondsLeft = if (!isRunningHere) pausedInfo else null,
                    onToggleDone = { onToggleTask(step) },
                    onTimerAction = {
                        if (isRunningHere) onTimerPause() else onStartTaskTimer(step)
                    },
                    onDelete = { onDeleteTask(step) },
                )
            }
        }

        // Recent Synced Focus Sessions
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (showSkeleton) "RECENT 1-HR SESSIONS" else "RECENT 1-HR SESSIONS (${sessions.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = SeenColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        if (showSkeleton) {
            items(2) {
                SessionRowSkeletonCard(shimmerBrush)
            }
        } else if (sessions.isEmpty()) {
            item {
                Surface(
                    color = SeenColors.SurfaceSoft,
                    border = BorderStroke(1.dp, SeenColors.Hairline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Complete a 1-hour focus session here or on desktop and it will sync here automatically.",
                        fontSize = 12.sp,
                        color = SeenColors.Muted,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(sessions.take(8), key = { it.id }) { sess ->
                Surface(
                    color = SeenColors.SurfaceSoft,
                    border = BorderStroke(1.dp, SeenColors.Hairline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sess.taskTitle,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = sess.dateKey,
                                fontSize = 11.sp,
                                color = SeenColors.Muted,
                            )
                        }
                        Surface(
                            color = SeenColors.SurfaceCard,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = "${sess.totalMinutes} min",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.Ink,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUnlinkDialog) {
        AlertDialog(
            onDismissRequest = { showUnlinkDialog = false },
            title = { Text("Unlink SeenTasks Account?") },
            text = { Text("You will return to the Scan QR screen. You can scan a new QR from desktop Sep 1 hr anytime.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnlinkDialog = false
                        onUnlinkDevice()
                    }
                ) {
                    Text("Unlink", color = SeenColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showFreshDialog) {
        AlertDialog(
            onDismissRequest = { showFreshDialog = false },
            title = { Text("Start fresh today?") },
            text = { Text("Clears today's 1-hour queue while keeping every task title saved in your Previous 1-hour chips.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFreshDialog = false
                        onClearTodaySteps()
                    }
                ) {
                    Text("Clear today", color = SeenColors.PrimaryActive)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFreshDialog = false }) {
                    Text("Keep")
                }
            },
        )
    }
}

@Composable
private fun OneHourTaskRowCard(
    step: OneHourStep,
    isRunningHere: Boolean,
    runningSecondsLeft: Int?,
    pausedSecondsLeft: Int?,
    onToggleDone: () -> Unit,
    onTimerAction: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = if (isRunningHere) Color(0xFFFFF5EE) else SeenColors.SurfaceSoft,
        border = BorderStroke(
            width = if (isRunningHere) 1.5.dp else 1.dp,
            color = if (isRunningHere) SeenColors.Primary else SeenColors.Hairline,
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (step.done) SeenColors.Success else Color.White)
                    .clickable(onClick = onToggleDone),
                contentAlignment = Alignment.Center,
            ) {
                if (step.done) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Done",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(SeenColors.SurfaceCard)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onToggleDone),
            ) {
                Text(
                    text = step.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (step.done) SeenColors.Muted else SeenColors.Ink,
                    textDecoration = if (step.done) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (step.done) "Done" else if (isRunningHere) "Focus timer active" else if (pausedSecondsLeft != null) "Paused at ${formatSecondsMmSs(pausedSecondsLeft)}" else "Open",
                    fontSize = 11.sp,
                    color = if (isRunningHere) SeenColors.PrimaryActive else SeenColors.Muted,
                )
            }

            if (!step.done) {
                OutlinedButton(
                    onClick = onTimerAction,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    border = BorderStroke(
                        1.dp,
                        when {
                            isRunningHere -> SeenColors.Primary
                            pausedSecondsLeft != null -> SeenColors.Amber
                            else -> SeenColors.Hairline
                        },
                    ),
                ) {
                    Icon(
                        imageVector = when {
                            isRunningHere -> Icons.Rounded.Pause
                            pausedSecondsLeft != null -> Icons.Rounded.PlayArrow
                            else -> Icons.Rounded.Timer
                        },
                        contentDescription = null,
                        tint = if (isRunningHere) SeenColors.PrimaryActive else SeenColors.Ink,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = when {
                            runningSecondsLeft != null -> " ${formatSecondsMmSs(runningSecondsLeft)}"
                            pausedSecondsLeft != null -> " ${formatSecondsMmSs(pausedSecondsLeft)}"
                            else -> " Start 1h"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isRunningHere) SeenColors.PrimaryActive else SeenColors.Ink,
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete task",
                    tint = SeenColors.Muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
