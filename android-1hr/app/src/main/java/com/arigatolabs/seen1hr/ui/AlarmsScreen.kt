package com.arigatolabs.seen1hr.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arigatolabs.seen1hr.AlarmRingActivity
import com.arigatolabs.seen1hr.AlarmRingService
import com.arigatolabs.seen1hr.CompletionToneManager
import com.arigatolabs.seen1hr.StandaloneAlarmScheduler
import com.arigatolabs.seen1hr.TimerNotificationService
import com.arigatolabs.seen1hr.data.AlarmKind
import com.arigatolabs.seen1hr.data.AlarmStore
import com.arigatolabs.seen1hr.data.AlarmTimeCalculator
import com.arigatolabs.seen1hr.data.SeenAlarm
import kotlinx.coroutines.delay
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmsScreen(
    onPickAlarmRingtone: (currentUri: String?, onPicked: (String, String) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val store = remember { AlarmStore(context) }

    var alarms by remember { mutableStateOf(store.loadAlarms()) }
    var availableTags by remember { mutableStateOf(store.loadTags()) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var editingAlarm by remember { mutableStateOf<SeenAlarm?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    var hasExactPerm by remember { mutableStateOf(StandaloneAlarmScheduler.canScheduleExact(context)) }
    var hasNotifPerm by remember { mutableStateOf(TimerNotificationService.hasNotificationPermission(context)) }
    var hasFullScreenPerm by remember { mutableStateOf(StandaloneAlarmScheduler.canUseFullScreen(context)) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPerm = granted || TimerNotificationService.hasNotificationPermission(context)
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) {
                nowMs = System.currentTimeMillis()
                alarms = store.loadAlarms()
                availableTags = store.loadTags()
                hasExactPerm = StandaloneAlarmScheduler.canScheduleExact(context)
                hasNotifPerm = TimerNotificationService.hasNotificationPermission(context)
                hasFullScreenPerm = StandaloneAlarmScheduler.canUseFullScreen(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(Unit) {
        StandaloneAlarmScheduler.rescheduleAll(context)
        alarms = store.loadAlarms()
        var ticks = 0
        while (true) {
            val tNow = System.currentTimeMillis()
            nowMs = tNow
            ticks += 1
            if (ticks % 2 == 0) {
                alarms = store.loadAlarms()
            }
            delay(1_000L)
        }
    }

    val nextPair: Pair<SeenAlarm, Long>? = remember(alarms, nowMs) {
        alarms.mapNotNull { a ->
            val t = AlarmTimeCalculator.effectiveNextTriggerMs(a, nowMs)
            if (t != null) a to t else null
        }.minByOrNull { it.second }
    }

    val activeSnoozedAlarm = remember(alarms, nowMs) {
        alarms.firstOrNull { (it.snoozedUntilMs ?: 0L) > nowMs + 500L }
    }

    val ensureAlarmNotificationsIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val launchTestRing: (SeenAlarm) -> Unit = { alarm ->
        ensureAlarmNotificationsIfNeeded()
        val serviceIntent = Intent(context, AlarmRingService::class.java).apply {
            putExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            putExtra(StandaloneAlarmScheduler.EXTRA_IS_TEST, true)
            putExtra(StandaloneAlarmScheduler.EXTRA_IS_SNOOZE, false)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        }
        // Also open full-screen UI directly from foreground so OEM BAL rules never block Test Ring
        runCatching {
            context.startActivity(
                Intent(context, AlarmRingActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID, alarm.id)
                    putExtra(StandaloneAlarmScheduler.EXTRA_IS_TEST, true)
                    putExtra(StandaloneAlarmScheduler.EXTRA_IS_SNOOZE, false)
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SeenColors.Canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!hasExactPerm || !hasNotifPerm || !hasFullScreenPerm) {
            item {
                PermissionHealthBanner(
                    needsExact = !hasExactPerm,
                    needsNotif = !hasNotifPerm,
                    needsFullScreen = !hasFullScreenPerm,
                    onRequestExact = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        }
                    },
                    onRequestNotif = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onRequestFullScreen = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        }
                    },
                )
            }
        }

        // Sleek Hero Card with Animated Chick Companion (Pic 1 vibe)
        item {
            AlarmHeroCompanionCard(
                nextAlarm = nextPair?.first,
                nextTriggerMs = nextPair?.second,
                nowMs = nowMs,
                activeSnoozed = activeSnoozedAlarm,
                hasAnyAlarms = alarms.isNotEmpty(),
                onCancelSnooze = { id ->
                    alarms = StandaloneAlarmScheduler.cancelSnooze(context, id)
                },
                onAddAlarm = {
                    editingAlarm = SeenAlarm()
                    showEditor = true
                },
                onQuickTestTone = {
                    val sample = nextPair?.first ?: alarms.firstOrNull() ?: SeenAlarm()
                    launchTestRing(sample)
                },
            )
        }

        // Quick One-Tap Nap / Reminder Row
        item {
            QuickAlarmPresetsStrip(
                onQuickCreate = { mins, label, tag ->
                    ensureAlarmNotificationsIfNeeded()
                    val now = System.currentTimeMillis()
                    val quick = SeenAlarm(
                        id = UUID.randomUUID().toString(),
                        label = label,
                        tag = tag,
                        kind = AlarmKind.QUICK_TIMER,
                        quickMinutes = mins,
                        nextTriggerAtMs = AlarmTimeCalculator.computeNextQuickTriggerMs(mins, now),
                        enabled = true,
                    )
                    StandaloneAlarmScheduler.saveAndScheduleAlarm(context, quick)
                    alarms = store.loadAlarms()
                }
            )
        }

        // Saved Alarms Section
        item {
            val activeCount = alarms.count { it.enabled || (it.snoozedUntilMs ?: 0L) > nowMs + 500L }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (alarms.isEmpty()) "Your Alarms" else "Your Alarms ($activeCount on)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SeenColors.Ink,
                )
                Text(
                    text = "Offline · phone only",
                    fontSize = 11.sp,
                    color = SeenColors.Muted,
                )
            }
        }

        if (alarms.isEmpty()) {
            item {
                Surface(
                    color = SeenColors.SurfaceSoft,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(0.8.dp, SeenColors.Hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "No alarms set yet",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SeenColors.Ink,
                        )
                        Text(
                            text = "Tap + New Alarm above or pick a quick nap preset — works with zero internet & survives restarts.",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                        )
                    }
                }
            }
        } else {
            items(alarms, key = { it.id }) { alarm ->
                AlarmItemCard(
                    alarm = alarm,
                    nowMs = nowMs,
                    onToggle = { on ->
                        alarms = StandaloneAlarmScheduler.toggleAlarmEnabled(context, alarm.id, on)
                    },
                    onEdit = {
                        editingAlarm = alarm
                        showEditor = true
                    },
                    onSkipNext = {
                        alarms = StandaloneAlarmScheduler.skipNextOccurrence(context, alarm.id)
                    },
                    onTestRing = {
                        launchTestRing(alarm)
                    },
                    onDelete = {
                        alarms = StandaloneAlarmScheduler.deleteAlarm(context, alarm.id)
                    },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }

    if (showEditor && editingAlarm != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                CompletionToneManager.stopAll()
                showEditor = false
            },
            sheetState = sheetState,
            containerColor = SeenColors.Canvas,
            dragHandle = null,
        ) {
            key(editingAlarm?.id) {
                AlarmEditorSheetContent(
                    initial = editingAlarm!!,
                    tags = availableTags,
                    onAddTag = { newTag ->
                        availableTags = store.addCustomTag(newTag)
                    },
                    onRemoveTag = { oldTag ->
                        availableTags = store.removeCustomTag(oldTag)
                    },
                    onPickAlarmRingtone = onPickAlarmRingtone,
                    onClose = {
                        CompletionToneManager.stopAll()
                        showEditor = false
                    },
                    onSave = { saved ->
                        ensureAlarmNotificationsIfNeeded()
                        CompletionToneManager.stopAll()
                        StandaloneAlarmScheduler.saveAndScheduleAlarm(context, saved)
                        alarms = store.loadAlarms()
                        showEditor = false
                    },
                )
            }
        }
    }
}

@Composable
private fun PermissionHealthBanner(
    needsExact: Boolean,
    needsNotif: Boolean,
    needsFullScreen: Boolean,
    onRequestExact: () -> Unit,
    onRequestNotif: () -> Unit,
    onRequestFullScreen: () -> Unit,
) {
    Surface(
        color = Color(0xFFFFF8ED),
        border = BorderStroke(0.8.dp, Color(0xFFF3D5A5)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = Color(0xFF9A3412),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Allow alarm reliability permissions so rings never delay:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF9A3412),
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (needsExact) {
                    OutlinedButton(onClick = onRequestExact, shape = RoundedCornerShape(999.dp)) {
                        Text("Allow Exact Alarms", fontSize = 11.sp)
                    }
                }
                if (needsNotif) {
                    OutlinedButton(onClick = onRequestNotif, shape = RoundedCornerShape(999.dp)) {
                        Text("Allow Notifications", fontSize = 11.sp)
                    }
                }
                if (needsFullScreen) {
                    OutlinedButton(onClick = onRequestFullScreen, shape = RoundedCornerShape(999.dp)) {
                        Text("Allow Lock-Screen Wake", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmHeroCompanionCard(
    nextAlarm: SeenAlarm?,
    nextTriggerMs: Long?,
    nowMs: Long,
    activeSnoozed: SeenAlarm?,
    hasAnyAlarms: Boolean,
    onCancelSnooze: (String) -> Unit,
    onAddAlarm: () -> Unit,
    onQuickTestTone: () -> Unit,
) {
    val mood = if (nextAlarm != null && nextTriggerMs != null) {
        AlarmMascotMood.Growing
    } else {
        AlarmMascotMood.Sleeping
    }

    val diffMs = if (nextTriggerMs != null) (nextTriggerMs - nowMs).coerceAtLeast(0L) else null
    val heroDigits = if (diffMs != null) AlarmTimeCalculator.formatCountdown(diffMs) else "--:--"
    val nextClockLabel = nextTriggerMs?.let { AlarmTimeCalculator.formatTriggerTime12h(it) }

    Surface(
        color = Color.White,
        border = BorderStroke(0.9.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = SeenColors.SurfaceSoft,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = if (nextAlarm != null) "NEXT · ${nextAlarm.tag.uppercase()}" else "OFFLINE ALARM",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = if (nextAlarm != null) SeenColors.PrimaryActive else SeenColors.Muted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                IconButton(onClick = onQuickTestTone, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = "Preview lock-screen alarm",
                        tint = SeenColors.Ink,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            AlarmCompanionMascot(
                mood = mood,
                size = 128.dp,
            )

            Text(
                text = heroDigits,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = SeenColors.Ink,
            )

            Text(
                text = when {
                    nextAlarm != null && nextClockLabel != null ->
                        "${nextAlarm.label} · rings at $nextClockLabel"
                    hasAnyAlarms -> "Sleeping quietly · toggle an alarm below"
                    else -> "Ready to wake you on schedule…"
                },
                fontSize = 13.sp,
                color = SeenColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (activeSnoozed != null && activeSnoozed.snoozedUntilMs != null) {
                val untilStr = AlarmTimeCalculator.formatTriggerTime12h(activeSnoozed.snoozedUntilMs)
                Surface(
                    color = Color(0xFFFFF4ED),
                    border = BorderStroke(0.8.dp, SeenColors.Primary.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Snooze,
                                contentDescription = null,
                                tint = SeenColors.PrimaryActive,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Snoozed until $untilStr",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = SeenColors.Ink,
                            )
                        }
                        Text(
                            text = "Cancel",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = SeenColors.PrimaryActive,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onCancelSnooze(activeSnoozed.id) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onQuickTestTone,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, SeenColors.Hairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = SeenColors.Ink,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(" Test Ring", fontSize = 13.sp, color = SeenColors.Ink)
                }

                Button(
                    onClick = onAddAlarm,
                    colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Ink),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(" New Alarm", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun QuickAlarmPresetsStrip(
    onQuickCreate: (minutes: Int, label: String, tag: String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            Triple(10, "10m Stretch", "Break"),
            Triple(20, "20m Power Nap", "Wake Up"),
            Triple(25, "25m Sprint", "Focus"),
            Triple(45, "45m Deep Block", "Work"),
        ).forEach { (mins, label, tag) ->
            Surface(
                onClick = { onQuickCreate(mins, label, tag) },
                color = SeenColors.SurfaceSoft,
                border = BorderStroke(0.8.dp, SeenColors.Hairline),
                shape = RoundedCornerShape(999.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = SeenColors.PrimaryActive,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "+ ${mins}m ${tag}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = SeenColors.Ink,
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmItemCard(
    alarm: SeenAlarm,
    nowMs: Long,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onSkipNext: () -> Unit,
    onTestRing: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val (hm, ampm) = AlarmTimeCalculator.formatTime12h(alarm.hour24, alarm.minute)
    val isSnoozed = (alarm.snoozedUntilMs ?: 0L) > nowMs + 500L
    val isArmed = alarm.enabled || isSnoozed
    val effectiveMs = AlarmTimeCalculator.effectiveNextTriggerMs(alarm, nowMs)
    val ringText = effectiveMs?.let { AlarmTimeCalculator.formatCountdown(it - nowMs) }

    Surface(
        onClick = onEdit,
        color = if (isArmed) Color.White else SeenColors.SurfaceSoft,
        border = BorderStroke(0.9.dp, if (isArmed) SeenColors.Hairline else Color.Transparent),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (alarm.kind == AlarmKind.CLOCK) {
                        Text(
                            text = hm,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isArmed) SeenColors.Ink else SeenColors.Muted,
                        )
                        Text(
                            text = ampm,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isArmed) SeenColors.PrimaryActive else SeenColors.Muted,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    } else {
                        Text(
                            text = "${alarm.quickMinutes}m",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (isArmed) SeenColors.Ink else SeenColors.Muted,
                        )
                        Text(
                            text = if (alarm.timedReminderEnabled) "LOOP" else "TIMER",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = SeenColors.PrimaryActive,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }
                    Surface(
                        color = if (isArmed) SeenColors.Ink else SeenColors.SurfaceCard,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        Text(
                            text = alarm.tag,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isArmed) Color.White else SeenColors.Muted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                Text(
                    text = buildString {
                        append(alarm.label)
                        append(" · ")
                        append(AlarmTimeCalculator.formatRepeatSummary(alarm))
                        if (isSnoozed && ringText != null) {
                            append(" · Snoozed · in $ringText")
                        } else if (alarm.skippedTriggerAtMs != null && alarm.enabled) {
                            append(" · Skipped next")
                        } else if (ringText != null && alarm.enabled) {
                            append(" · in $ringText")
                        }
                    },
                    fontSize = 12.sp,
                    color = SeenColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = isArmed,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = SeenColors.Ink,
                        uncheckedThumbColor = SeenColors.Muted,
                        uncheckedTrackColor = SeenColors.SurfaceCard,
                    ),
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Alarm options",
                            tint = SeenColors.Muted,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Test Ring") },
                            leadingIcon = { Icon(Icons.Rounded.VolumeUp, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onTestRing()
                            },
                        )
                        if (alarm.kind == AlarmKind.CLOCK && alarm.repeatDays.isNotEmpty() && alarm.enabled) {
                            DropdownMenuItem(
                                text = { Text("Skip Next Occurrence") },
                                leadingIcon = { Icon(Icons.Rounded.SkipNext, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onSkipNext()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete", color = SeenColors.Error) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = SeenColors.Error) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmEditorSheetContent(
    initial: SeenAlarm,
    tags: List<String>,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    onPickAlarmRingtone: (currentUri: String?, onPicked: (String, String) -> Unit) -> Unit,
    onClose: () -> Unit,
    onSave: (SeenAlarm) -> Unit,
) {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(initial.kind) }
    var hour24 by remember { mutableIntStateOf(initial.hour24) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var repeatDays by remember { mutableStateOf(initial.repeatDays) }
    var quickMinutes by remember { mutableIntStateOf(initial.quickMinutes) }
    var timedReminderEnabled by remember { mutableStateOf(initial.timedReminderEnabled) }
    var label by remember { mutableStateOf(initial.label) }
    var selectedTag by remember { mutableStateOf(initial.tag) }
    var snoozeEnabled by remember { mutableStateOf(initial.snoozeEnabled) }
    var snoozeMinutes by remember { mutableIntStateOf(initial.snoozeMinutes) }
    var gradualVolume by remember { mutableStateOf(initial.gradualVolume) }
    var vibrate by remember { mutableStateOf(initial.vibrate) }
    var toneId by remember { mutableStateOf(initial.toneId) }
    var customToneUri by remember { mutableStateOf(initial.customToneUri) }
    var customToneTitle by remember { mutableStateOf(initial.customToneTitle) }

    var editingTags by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var newTagDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Top Header with Close X + Segmented Switcher (Clock Alarm | Quick Timer) — Pic 3 style
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                onClick = onClose,
                color = SeenColors.SurfaceCard,
                shape = CircleShape,
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = SeenColors.Ink,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Surface(
                color = SeenColors.SurfaceSoft,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.8.dp, SeenColors.Hairline),
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    EditorModePill(
                        label = "Clock Alarm",
                        selected = kind == AlarmKind.CLOCK,
                        onClick = { kind = AlarmKind.CLOCK },
                    )
                    EditorModePill(
                        label = "Quick Timer",
                        selected = kind == AlarmKind.QUICK_TIMER,
                        onClick = { kind = AlarmKind.QUICK_TIMER },
                    )
                }
            }

            Spacer(modifier = Modifier.width(36.dp))
        }

        if (kind == AlarmKind.CLOCK) {
            ClockTimePickerCard(
                hour24 = hour24,
                minute = minute,
                onChange = { h, m ->
                    hour24 = h
                    minute = m
                },
            )
            WeekdayRepeatCard(
                selectedDays = repeatDays,
                onChange = { repeatDays = it },
            )
        } else {
            // Quick Timer + Timed Reminder (Pic 3 style)
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(0.8.dp, SeenColors.Hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "Timed reminder",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.Ink,
                            )
                            Text(
                                text = if (timedReminderEnabled) "Repeats every $quickMinutes min" else "One-time countdown alarm",
                                fontSize = 12.sp,
                                color = SeenColors.Muted,
                            )
                        }
                        Switch(
                            checked = timedReminderEnabled,
                            onCheckedChange = { timedReminderEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SeenColors.Ink,
                            ),
                        )
                    }

                    Text(
                        text = "Ring in : ${quickMinutes} min",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SeenColors.Ink,
                    )
                    Slider(
                        value = quickMinutes.toFloat(),
                        onValueChange = { quickMinutes = it.toInt().coerceIn(1, 120) },
                        valueRange = 1f..120f,
                        colors = SliderDefaults.colors(
                            thumbColor = SeenColors.Ink,
                            activeTrackColor = SeenColors.Ink,
                            inactiveTrackColor = SeenColors.SurfaceCard,
                        ),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(5, 10, 15, 25, 45, 60).forEach { m ->
                            Surface(
                                onClick = { quickMinutes = m },
                                color = if (quickMinutes == m) SeenColors.Ink else SeenColors.SurfaceSoft,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = "${m}m",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (quickMinutes == m) Color.White else SeenColors.Ink,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Snooze + Gentle Volume + Vibration Card
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(0.8.dp, SeenColors.Hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Snooze", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SeenColors.Ink)
                    Switch(
                        checked = snoozeEnabled,
                        onCheckedChange = { snoozeEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SeenColors.Ink,
                        ),
                    )
                }
                AnimatedVisibility(visible = snoozeEnabled) {
                    Column {
                        Text(
                            text = "Snooze duration : ${snoozeMinutes} min",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                        )
                        Slider(
                            value = snoozeMinutes.toFloat(),
                            onValueChange = { snoozeMinutes = it.toInt().coerceIn(1, 30) },
                            valueRange = 1f..30f,
                            colors = SliderDefaults.colors(
                                thumbColor = SeenColors.Ink,
                                activeTrackColor = SeenColors.Ink,
                                inactiveTrackColor = SeenColors.SurfaceCard,
                            ),
                        )
                    }
                }

                HorizontalDivider(color = SeenColors.Hairline, thickness = 0.7.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Gradual volume", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SeenColors.Ink)
                        Text("Ramps softly over 15s", fontSize = 11.sp, color = SeenColors.Muted)
                    }
                    Switch(
                        checked = gradualVolume,
                        onCheckedChange = { gradualVolume = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SeenColors.Ink,
                        ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Vibration", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SeenColors.Ink)
                    Switch(
                        checked = vibrate,
                        onCheckedChange = { vibrate = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SeenColors.Ink,
                        ),
                    )
                }
            }
        }

        // Tone Picker Strip
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(0.8.dp, SeenColors.Hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Ringtone", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SeenColors.Ink)
                    TextButton(
                        onClick = {
                            onPickAlarmRingtone(customToneUri) { uriStr, title ->
                                toneId = "device_custom"
                                customToneUri = uriStr
                                customToneTitle = title
                                CompletionToneManager.previewTone(context, "device_custom", uriStr)
                            }
                        }
                    ) {
                        Text(customToneTitle ?: "Phone Tone", fontSize = 12.sp, color = SeenColors.PrimaryActive)
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompletionToneManager.curatedTunes.forEach { tune ->
                        val active = toneId == tune.id
                        Surface(
                            onClick = {
                                toneId = tune.id
                                CompletionToneManager.previewTone(context, tune.id, null)
                            },
                            color = if (active) SeenColors.Ink else SeenColors.SurfaceSoft,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = tune.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (active) Color.White else SeenColors.Ink,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            toneId = "silent"
                            CompletionToneManager.stopAll()
                        },
                        color = if (toneId == "silent") SeenColors.Ink else SeenColors.SurfaceSoft,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "Vibrate Only",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (toneId == "silent") Color.White else SeenColors.Ink,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        // Tag 2-column Card Grid (Matches Pic 3!)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Tag", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = SeenColors.Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { editingTags = !editingTags },
                        color = if (editingTags) SeenColors.Ink else SeenColors.SurfaceCard,
                        shape = CircleShape,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "•••",
                                fontSize = 10.sp,
                                color = if (editingTags) Color.White else SeenColors.Ink,
                            )
                        }
                    }
                    Surface(
                        onClick = { showAddTagDialog = true },
                        color = SeenColors.SurfaceCard,
                        shape = CircleShape,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Tag",
                                tint = SeenColors.Ink,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            tags.chunked(2).forEach { rowTags ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowTags.forEach { tag ->
                        val isSelected = tag.equals(selectedTag, ignoreCase = true)
                        val isDefaultTag = AlarmTimeCalculator.defaultTags.any { it.equals(tag, ignoreCase = true) }
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) SeenColors.Ink else Color.White,
                            label = "tag_bg",
                        )
                        Surface(
                            onClick = { selectedTag = tag },
                            color = bg,
                            border = BorderStroke(0.8.dp, if (isSelected) SeenColors.Ink else SeenColors.Hairline),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = tag,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else SeenColors.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (editingTags && !isDefaultTag) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                onRemoveTag(tag)
                                                if (isSelected) selectedTag = AlarmTimeCalculator.defaultTags.first()
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove tag",
                                            tint = if (isSelected) Color.White else SeenColors.Error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (rowTags.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        OutlinedTextField(
            value = label,
            onValueChange = { label = it.take(60) },
            label = { Text("Alarm Title (optional)") },
            placeholder = { Text(selectedTag) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                val now = System.currentTimeMillis()
                val cleanLabel = label.trim().ifBlank { "$selectedTag Alarm" }
                val saved = initial.copy(
                    label = cleanLabel,
                    tag = selectedTag,
                    kind = kind,
                    hour24 = hour24,
                    minute = minute,
                    repeatDays = repeatDays,
                    quickMinutes = quickMinutes,
                    timedReminderEnabled = timedReminderEnabled,
                    enabled = true,
                    snoozedUntilMs = null,
                    skippedTriggerAtMs = null,
                    nextTriggerAtMs = if (kind == AlarmKind.QUICK_TIMER) {
                        AlarmTimeCalculator.computeNextQuickTriggerMs(quickMinutes, now)
                    } else {
                        0L
                    },
                    snoozeEnabled = snoozeEnabled,
                    snoozeMinutes = snoozeMinutes,
                    gradualVolume = gradualVolume,
                    vibrate = vibrate,
                    toneId = toneId,
                    customToneUri = customToneUri,
                    customToneTitle = customToneTitle,
                )
                onSave(saved)
            },
            colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Ink),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
        ) {
            Text("Save Alarm", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }

        Spacer(modifier = Modifier.height(10.dp))
    }

    if (showAddTagDialog) {
        AlertDialog(
            onDismissRequest = { showAddTagDialog = false },
            title = { Text("Add Custom Tag") },
            text = {
                OutlinedTextField(
                    value = newTagDraft,
                    onValueChange = { newTagDraft = it.take(24) },
                    label = { Text("Tag name") },
                    placeholder = { Text("e.g. Meditation") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newTagDraft.trim()
                        if (clean.isNotEmpty()) {
                            onAddTag(clean)
                            selectedTag = clean
                        }
                        newTagDraft = ""
                        showAddTagDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Ink),
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTagDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun EditorModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (selected) Color.White else Color.Transparent,
        shape = RoundedCornerShape(11.dp),
        shadowElevation = if (selected) 1.dp else 0.dp,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) SeenColors.Ink else SeenColors.Muted,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun ClockTimePickerCard(
    hour24: Int,
    minute: Int,
    onChange: (Int, Int) -> Unit,
) {
    val isPm = hour24 >= 12
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    fun updateHour12(next12: Int, pm: Boolean) {
        val wrapped = ((next12 - 1 + 12) % 12) + 1
        val next24 = when {
            !pm && wrapped == 12 -> 0
            pm && wrapped == 12 -> 12
            pm -> wrapped + 12
            else -> wrapped
        }
        onChange(next24, minute)
    }

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(0.8.dp, SeenColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hour Stepper
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StepperMiniButton("+") { updateHour12(hour12 + 1, isPm) }
                    Text(
                        text = "%02d".format(hour12),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = SeenColors.Ink,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    StepperMiniButton("−") { updateHour12(hour12 - 1, isPm) }
                }

                Text(":", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = SeenColors.Muted)

                // Minute Stepper
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StepperMiniButton("+") { onChange(hour24, (minute + 1) % 60) }
                    Text(
                        text = "%02d".format(minute),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = SeenColors.Ink,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    StepperMiniButton("−") { onChange(hour24, (minute + 59) % 60) }
                }

                // AM / PM Pill Switcher
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(false to "AM", true to "PM").forEach { (pmVal, txt) ->
                        val active = isPm == pmVal
                        Surface(
                            onClick = { updateHour12(hour12, pmVal) },
                            color = if (active) SeenColors.Ink else SeenColors.SurfaceSoft,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = txt,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else SeenColors.Muted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    Triple(5, 30, "5:30 AM"),
                    Triple(6, 0, "6:00 AM"),
                    Triple(7, 0, "7:00 AM"),
                    Triple(9, 0, "9:00 AM"),
                    Triple(22, 0, "10:00 PM"),
                ).forEach { (h, m, labelStr) ->
                    Surface(
                        onClick = { onChange(h, m) },
                        color = if (hour24 == h && minute == m) SeenColors.SurfaceCard else SeenColors.SurfaceSoft,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = labelStr,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = SeenColors.Ink,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperMiniButton(symbol: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = SeenColors.SurfaceSoft,
        shape = CircleShape,
        modifier = Modifier.size(34.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = symbol, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = SeenColors.Ink)
        }
    }
}

@Composable
private fun WeekdayRepeatCard(
    selectedDays: Set<Int>,
    onChange: (Set<Int>) -> Unit,
) {
    val daySlots = listOf(
        7 to "S",
        1 to "M",
        2 to "T",
        3 to "W",
        4 to "T",
        5 to "F",
        6 to "S",
    )
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(0.8.dp, SeenColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Repeat", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SeenColors.Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Once" to emptySet(),
                        "Weekdays" to setOf(1, 2, 3, 4, 5),
                        "Daily" to setOf(1, 2, 3, 4, 5, 6, 7),
                    ).forEach { (txt, preset) ->
                        val active = selectedDays == preset
                        Text(
                            text = txt,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) SeenColors.PrimaryActive else SeenColors.Muted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onChange(preset) }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                daySlots.forEach { (dayNum, shortChar) ->
                    val active = dayNum in selectedDays
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (active) SeenColors.Ink else SeenColors.SurfaceSoft)
                            .border(
                                width = 0.8.dp,
                                color = if (active) SeenColors.Ink else SeenColors.Hairline,
                                shape = CircleShape,
                            )
                            .clickable {
                                onChange(if (active) selectedDays - dayNum else selectedDays + dayNum)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = shortChar,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) Color.White else SeenColors.Ink,
                        )
                    }
                }
            }
        }
    }
}
