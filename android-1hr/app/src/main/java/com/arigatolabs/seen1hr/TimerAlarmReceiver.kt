package com.arigatolabs.seen1hr

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.arigatolabs.seen1hr.data.AuthPairingManager
import com.arigatolabs.seen1hr.data.TimerPersistence
import com.arigatolabs.seen1hr.data.TimerSettingsStore
import java.time.Instant
import java.util.UUID

object TimerAlarmScheduler {
    private const val PREFS_NAME = "seen_1hr_prefs"
    private const val KEY_PENDING_LOG_SID = "pendingCompletionLogSid"
    private const val KEY_PENDING_LOG_ISO = "pendingCompletionIso"
    private const val REQUEST_CODE = 4201
    const val ALARM_NOTIFICATION_ID = 2002
    const val ALARM_CHANNEL_ID = "seen_1hr_alarm_complete"

    @Volatile
    var isAppInForeground: Boolean = false

    fun scheduleExactCompletion(
        context: Context,
        endTimeMs: Long,
        taskTitle: String,
        totalMinutes: Int,
        hasExtended: Boolean,
    ) {
        if (endTimeMs <= System.currentTimeMillis() + 500L) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = buildAlarmPendingIntent(context, taskTitle, totalMinutes, hasExtended)
        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endTimeMs, pending)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endTimeMs, pending)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endTimeMs, pending)
        } catch (_: Exception) {
        }
    }

    fun cancelCompletionAlarm(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TimerAlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) {
            am.cancel(pending)
            pending.cancel()
        }
    }

    fun markPendingFirestoreLog(context: Context, sessionId: String, completedAtIso: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_LOG_SID, sessionId)
            .putString(KEY_PENDING_LOG_ISO, completedAtIso)
            .apply()
    }

    fun consumePendingFirestoreLog(context: Context): Pair<String, String>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sid = prefs.getString(KEY_PENDING_LOG_SID, null)?.takeIf { it.isNotBlank() } ?: return null
        val iso = prefs.getString(KEY_PENDING_LOG_ISO, null)?.takeIf { it.isNotBlank() }
            ?: Instant.now().toString()
        prefs.edit().remove(KEY_PENDING_LOG_SID).remove(KEY_PENDING_LOG_ISO).apply()
        return sid to iso
    }

    fun cancelCompletionNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(ALARM_NOTIFICATION_ID)
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        taskTitle: String,
        totalMinutes: Int,
        hasExtended: Boolean,
    ): PendingIntent {
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_TASK_TITLE, taskTitle)
            putExtra(EXTRA_TOTAL_MIN, totalMinutes)
            putExtra(EXTRA_HAS_EXTENDED, hasExtended)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    const val EXTRA_TASK_TITLE = "extra_task_title"
    const val EXTRA_TOTAL_MIN = "extra_total_min"
    const val EXTRA_HAS_EXTENDED = "extra_has_extended"
    const val ACTION_DISMISS_ALARM = "com.arigatolabs.seen1hr.ACTION_DISMISS_ALARM"
}

class TimerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == TimerAlarmScheduler.ACTION_DISMISS_ALARM) {
            CompletionToneManager.stopAll()
            TimerAlarmScheduler.cancelCompletionNotification(context)
            runCatching { context.stopService(Intent(context, TimerOverlayService::class.java)) }
            return
        }

        // If MainActivity is already visible, MainActivity handles completion UI cleanly
        if (TimerAlarmScheduler.isAppInForeground) return

        val authManager = AuthPairingManager(context)
        val timer = TimerPersistence.decode(authManager.loadTimerStateJson())
        val nowMs = System.currentTimeMillis()
        // Ignore stale alarm if timer was already paused, reset, or rescheduled into the future
        if (!timer.active && !timer.running && !timer.completed) return
        if (timer.running && (timer.endTimeMs ?: 0L) > nowMs + 2_000L) return

        val wakeLock = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.run {
            newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "seen1hr:TimerCompleteWake").apply {
                acquire(6_000L)
            }
        }

        try {
            val taskTitle = timer.taskTitle.ifBlank {
                intent?.getStringExtra(TimerAlarmScheduler.EXTRA_TASK_TITLE) ?: "1 Hr Deep Work"
            }
            val totalMin = (timer.durationMinutes + timer.extendedMinutes).coerceAtLeast(1)
            val hasExtended = timer.hasExtended
            val sid = timer.sessionId ?: UUID.randomUUID().toString()
            val nowIso = Instant.now().toString()

            val nextPaused = timer.pausedTasks.toMutableMap()
            timer.taskId?.let { nextPaused.remove(it) }
            val completedState = timer.copy(
                active = true,
                running = false,
                paused = false,
                completed = true,
                secondsLeft = 0,
                endTimeMs = null,
                sessionId = sid,
                pausedTasks = nextPaused,
            )
            authManager.saveTimerStateJson(TimerPersistence.encode(completedState))
            TimerAlarmScheduler.markPendingFirestoreLog(context, sid, nowIso)
            TimerNotificationService.stopNotification(context)

            val settings = TimerSettingsStore(context).load()
            CompletionToneManager.playSavedCompletion(context)

            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            val isLocked = km?.isKeyguardLocked == true
            val canOverlay = Settings.canDrawOverlays(context)

            val completeActivityIntent = Intent(context, TimerCompleteActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(TimerAlarmScheduler.EXTRA_TASK_TITLE, taskTitle)
                putExtra(TimerAlarmScheduler.EXTRA_TOTAL_MIN, totalMin)
                putExtra(TimerAlarmScheduler.EXTRA_HAS_EXTENDED, hasExtended)
            }

            postAlarmNotification(
                context = context,
                taskTitle = taskTitle,
                totalMin = totalMin,
                completeIntent = completeActivityIntent,
                enableFullScreen = settings.lockScreenEnabled,
            )

            // If unlocked in another app and user enabled Floating Overlay, show crisp top overlay card
            if (!isLocked && settings.overlayEnabled && canOverlay) {
                val overlayIntent = Intent(context, TimerOverlayService::class.java).apply {
                    putExtra(TimerAlarmScheduler.EXTRA_TASK_TITLE, taskTitle)
                    putExtra(TimerAlarmScheduler.EXTRA_TOTAL_MIN, totalMin)
                    putExtra(TimerAlarmScheduler.EXTRA_HAS_EXTENDED, hasExtended)
                }
                runCatching { context.startService(overlayIntent) }
            }
        } finally {
            try {
                if (wakeLock?.isHeld == true) wakeLock.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun postAlarmNotification(
        context: Context,
        taskTitle: String,
        totalMin: Int,
        completeIntent: Intent,
        enableFullScreen: Boolean,
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (nm.getNotificationChannel(TimerAlarmScheduler.ALARM_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    TimerAlarmScheduler.ALARM_CHANNEL_ID,
                    "Focus Session Complete",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Alerts & lock screen view when focus session finishes"
                    setSound(null, null) // Handled cleanly by CompletionToneManager
                    enableVibration(false)
                }
                nm.createNotificationChannel(ch)
            }
        }

        val fullScreenPending = PendingIntent.getActivity(
            context,
            4202,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openMainPending = PendingIntent.getActivity(
            context,
            4203,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismissPending = PendingIntent.getBroadcast(
            context,
            4204,
            Intent(context, TimerAlarmReceiver::class.java).apply {
                action = TimerAlarmScheduler.ACTION_DISMISS_ALARM
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val logoBitmap = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.arigato_logo)
        }.getOrNull()

        val builder = NotificationCompat.Builder(context, TimerAlarmScheduler.ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setLargeIcon(logoBitmap)
            .setContentTitle("$taskTitle · Done!")
            .setContentText("${totalMin}m focus session finished")
            .setContentIntent(openMainPending)
            .setDeleteIntent(dismissPending)
            .addAction(0, "Done / Stop Tune", dismissPending)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)

        if (enableFullScreen) {
            builder.setFullScreenIntent(fullScreenPending, true)
        }

        if (TimerNotificationService.hasNotificationPermission(context)) {
            nm.notify(TimerAlarmScheduler.ALARM_NOTIFICATION_ID, builder.build())
        }
    }
}
