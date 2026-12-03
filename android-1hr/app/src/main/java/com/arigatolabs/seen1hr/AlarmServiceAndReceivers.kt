package com.arigatolabs.seen1hr

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.arigatolabs.seen1hr.data.AlarmStore
import com.arigatolabs.seen1hr.data.AlarmTimeCalculator
import com.arigatolabs.seen1hr.data.SeenAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class StandaloneAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val alarmId = intent.getStringExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID)

        when (action) {
            StandaloneAlarmScheduler.ACTION_DISMISS_ALARM -> {
                StandaloneAlarmScheduler.dismissActiveAlarm(context, alarmId)
                sendBroadcastCloseRingUi(context)
            }
            StandaloneAlarmScheduler.ACTION_SNOOZE_ALARM -> {
                StandaloneAlarmScheduler.snoozeActiveAlarm(context, alarmId)
                sendBroadcastCloseRingUi(context)
            }
            StandaloneAlarmScheduler.ACTION_CANCEL_SNOOZE -> {
                if (!alarmId.isNullOrBlank()) {
                    StandaloneAlarmScheduler.cancelSnooze(context, alarmId)
                }
            }
            StandaloneAlarmScheduler.ACTION_TRIGGER_ALARM -> {
                val id = alarmId ?: return
                val isSnooze = intent.getBooleanExtra(StandaloneAlarmScheduler.EXTRA_IS_SNOOZE, false)
                val wakeLock = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.run {
                    newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "seen1hr:StandaloneAlarmReceiverWake").apply {
                        acquire(8_000L)
                    }
                }
                try {
                    StandaloneAlarmScheduler.advanceScheduleOnFire(context, id, isSnooze)
                    val serviceIntent = Intent(context, AlarmRingService::class.java).apply {
                        putExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID, id)
                        putExtra(StandaloneAlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
                        putExtra(StandaloneAlarmScheduler.EXTRA_IS_TEST, false)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }
                } finally {
                    try {
                        if (wakeLock?.isHeld == true) wakeLock.release()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun sendBroadcastCloseRingUi(context: Context) {
        context.sendBroadcast(
            Intent(AlarmRingActivity.ACTION_CLOSE_RING_UI).setPackage(context.packageName)
        )
    }
}

class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                StandaloneAlarmScheduler.rescheduleAll(context)
            }
        }
    }
}

class AlarmRingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ringLoopJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var activeAlarmId: String? = null
    private var isTestRing: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val alarmId = intent?.getStringExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID)
        isTestRing = intent?.getBooleanExtra(StandaloneAlarmScheduler.EXTRA_IS_TEST, false) == true
        val isSnooze = intent?.getBooleanExtra(StandaloneAlarmScheduler.EXTRA_IS_SNOOZE, false) == true

        val alarm: SeenAlarm = alarmId?.let { AlarmStore(this).getAlarmById(it) }
            ?: SeenAlarm(id = alarmId ?: "preview", label = "Morning Alarm", tag = "Wake Up")

        activeAlarmId = alarm.id
        if (!isTestRing) {
            AlarmStore(this).setActiveRingingAlarmId(alarm.id)
        }

        acquireCpuWakeLock()
        startForegroundWithFullScreenAlert(alarm, isSnooze)
        startAlarmAudioAndSafetyTimer(alarm)

        return START_NOT_STICKY
    }

    private fun acquireCpuWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "seen1hr:AlarmRingingLock").apply {
                acquire(6 * 60_000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun startForegroundWithFullScreenAlert(alarm: SeenAlarm, isSnooze: Boolean) {
        StandaloneAlarmScheduler.ensureNotificationChannels(this)

        val ringActivityIntent = Intent(this, AlarmRingActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            putExtra(StandaloneAlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
            putExtra(StandaloneAlarmScheduler.EXTRA_IS_TEST, isTestRing)
        }
        val fullScreenPending = PendingIntent.getActivity(
            this,
            30_101,
            ringActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismissPending = PendingIntent.getBroadcast(
            this,
            30_102,
            Intent(this, StandaloneAlarmReceiver::class.java).apply {
                action = StandaloneAlarmScheduler.ACTION_DISMISS_ALARM
                putExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozePending = PendingIntent.getBroadcast(
            this,
            30_103,
            Intent(this, StandaloneAlarmReceiver::class.java).apply {
                action = StandaloneAlarmScheduler.ACTION_SNOOZE_ALARM
                putExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val (hm, ampm) = AlarmTimeCalculator.formatTime12h(alarm.hour24, alarm.minute)
        val timeDisplay = if (alarm.kind == com.arigatolabs.seen1hr.data.AlarmKind.CLOCK) {
            "$hm $ampm"
        } else {
            "${alarm.quickMinutes}m Timer"
        }

        val builder = NotificationCompat.Builder(this, StandaloneAlarmScheduler.CHANNEL_RINGING)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("${alarm.label} · $timeDisplay")
            .setContentText(if (isSnooze) "Snoozed alarm · ${alarm.tag}" else "${alarm.tag} · Seen 1hr Alarm")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPending)
            .addAction(0, "Dismiss", dismissPending)

        if (alarm.snoozeEnabled) {
            builder.addAction(0, "Snooze ${alarm.snoozeMinutes}m", snoozePending)
        }

        if (StandaloneAlarmScheduler.canUseFullScreen(this)) {
            builder.setFullScreenIntent(fullScreenPending, true)
        }

        startForeground(StandaloneAlarmScheduler.RINGING_NOTIF_ID, builder.build())
        // Also launch full-screen activity directly when unlocked / allowed by system
        runCatching { startActivity(ringActivityIntent) }
    }

    private fun startAlarmAudioAndSafetyTimer(alarm: SeenAlarm) {
        ringLoopJob?.cancel()
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager = am

        // Request transient alarm focus so music pauses cleanly during wake-up alert
        if (am != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            focusRequest = req
            runCatching { am.requestAudioFocus(req) }
        }

        val inCall = am?.mode == AudioManager.MODE_IN_CALL ||
            am?.mode == AudioManager.MODE_IN_COMMUNICATION

        val startVol = when {
            inCall -> 0.18f
            alarm.gradualVolume -> 0.15f
            else -> 1f
        }

        CompletionToneManager.playAlarmLoop(
            context = this,
            toneId = alarm.toneId,
            customUri = alarm.customToneUri,
            initialVolume = startVol,
            vibrate = alarm.vibrate,
        )

        ringLoopJob = serviceScope.launch {
            if (!inCall && alarm.gradualVolume) {
                val steps = 15
                for (i in 1..steps) {
                    delay(1_000L)
                    val curInCall = (am?.mode == AudioManager.MODE_IN_CALL || am?.mode == AudioManager.MODE_IN_COMMUNICATION)
                    val targetVol = if (curInCall) 0.18f else (0.15f + 0.85f * (i.toFloat() / steps))
                    CompletionToneManager.setActiveVolume(targetVol)
                }
            }

            // Safety auto-stop after 5 minutes unacknowledged
            delay(5 * 60_000L)
            if (!isTestRing) {
                StandaloneAlarmScheduler.postMissedNotification(applicationContext, alarm)
            }
            sendBroadcast(Intent(AlarmRingActivity.ACTION_CLOSE_RING_UI).setPackage(packageName))
            stopSelf()
        }
    }

    override fun onDestroy() {
        ringLoopJob?.cancel()
        serviceScope.cancel()
        CompletionToneManager.stopAll()
        CompletionToneManager.stopVibration(this)
        AlarmStore(this).setActiveRingingAlarmId(null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { req -> runCatching { audioManager?.abandonAudioFocusRequest(req) } }
        }
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}
