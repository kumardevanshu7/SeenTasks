package com.arigatolabs.seen1hr

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.arigatolabs.seen1hr.data.AlarmKind
import com.arigatolabs.seen1hr.data.AlarmStore
import com.arigatolabs.seen1hr.data.AlarmTimeCalculator
import com.arigatolabs.seen1hr.data.SeenAlarm
import kotlin.math.abs

object StandaloneAlarmScheduler {
    const val CHANNEL_RINGING = "seen_1hr_alarm_ringing_v1"
    const val CHANNEL_SNOOZED = "seen_1hr_alarm_snoozed_v1"

    const val ACTION_TRIGGER_ALARM = "com.arigatolabs.seen1hr.ACTION_TRIGGER_STANDALONE_ALARM"
    const val ACTION_DISMISS_ALARM = "com.arigatolabs.seen1hr.ACTION_DISMISS_STANDALONE_ALARM"
    const val ACTION_SNOOZE_ALARM = "com.arigatolabs.seen1hr.ACTION_SNOOZE_STANDALONE_ALARM"
    const val ACTION_CANCEL_SNOOZE = "com.arigatolabs.seen1hr.ACTION_CANCEL_SNOOZE_STANDALONE_ALARM"

    const val EXTRA_ALARM_ID = "extra_standalone_alarm_id"
    const val EXTRA_IS_SNOOZE = "extra_standalone_is_snooze"
    const val EXTRA_IS_TEST = "extra_standalone_is_test"

    private const val SNOOZE_NOTIF_BASE = 31_000_000
    const val RINGING_NOTIF_ID = 30_001

    private fun mainRequestCode(alarmId: String): Int =
        100_000 + abs(alarmId.hashCode() % 900_000)

    private fun snoozeRequestCode(alarmId: String): Int =
        1_100_000 + abs(alarmId.hashCode() % 900_000)

    private fun snoozeNotifId(alarmId: String): Int =
        SNOOZE_NOTIF_BASE + abs(alarmId.hashCode() % 500_000)

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    fun canUseFullScreen(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_RINGING) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_RINGING,
                    "Alarms & Wake Reminders",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Full-screen ringing alerts for offline alarms"
                    setSound(null, null) // Audio managed cleanly by AlarmRingService with gradual fade & call check
                    enableVibration(false)
                    setBypassDnd(true)
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_SNOOZED) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_SNOOZED,
                    "Snoozed & Missed Alarms",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Shows snoozed alarm countdown and quick cancel button"
                    setSound(null, null)
                }
            )
        }
    }

    fun saveAndScheduleAlarm(context: Context, rawAlarm: SeenAlarm): SeenAlarm {
        val store = AlarmStore(context)
        val now = System.currentTimeMillis()
        val normalized = normalizeScheduleFields(rawAlarm, now)
        store.upsertAlarm(normalized)
        applyScheduleToOs(context, normalized)
        return normalized
    }

    fun normalizeScheduleFields(alarm: SeenAlarm, nowMs: Long = System.currentTimeMillis()): SeenAlarm {
        if (!alarm.enabled) {
            return alarm.copy(nextTriggerAtMs = 0L, snoozedUntilMs = null)
        }
        val nextBase = when (alarm.kind) {
            AlarmKind.CLOCK -> AlarmTimeCalculator.computeNextClockTriggerMs(
                hour24 = alarm.hour24,
                minute = alarm.minute,
                repeatDays = alarm.repeatDays,
                afterMs = nowMs,
                skippedTriggerMs = alarm.skippedTriggerAtMs,
            )
            AlarmKind.QUICK_TIMER -> {
                if (alarm.nextTriggerAtMs > nowMs + 1_000L) {
                    alarm.nextTriggerAtMs
                } else {
                    AlarmTimeCalculator.computeNextQuickTriggerMs(alarm.quickMinutes, nowMs)
                }
            }
        }
        val validSnooze = alarm.snoozedUntilMs?.takeIf { it > nowMs + 1_000L }
        return alarm.copy(
            nextTriggerAtMs = nextBase,
            snoozedUntilMs = validSnooze,
        )
    }

    fun applyScheduleToOs(context: Context, alarm: SeenAlarm) {
        cancelOsPending(context, alarm.id)
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = System.currentTimeMillis()

        val snoozeMs = alarm.snoozedUntilMs
        if (snoozeMs != null && snoozeMs > now + 500L) {
            scheduleExactClock(
                context = context,
                am = am,
                alarmId = alarm.id,
                triggerAtMs = snoozeMs,
                requestCode = snoozeRequestCode(alarm.id),
                isSnooze = true,
            )
        }

        if (alarm.enabled && alarm.nextTriggerAtMs > now + 500L) {
            scheduleExactClock(
                context = context,
                am = am,
                alarmId = alarm.id,
                triggerAtMs = alarm.nextTriggerAtMs,
                requestCode = mainRequestCode(alarm.id),
                isSnooze = false,
            )
        }
    }

    private fun scheduleExactClock(
        context: Context,
        am: AlarmManager,
        alarmId: String,
        triggerAtMs: Long,
        requestCode: Int,
        isSnooze: Boolean,
    ) {
        val triggerIntent = Intent(context, StandaloneAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
        }
        val firePending = PendingIntent.getBroadcast(
            context,
            requestCode,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode + 7,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        try {
            if (canScheduleExact(context)) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMs, showIntent), firePending)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, firePending)
            }
        } catch (_: SecurityException) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, firePending)
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }
    }

    fun cancelOsPending(context: Context, alarmId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (reqCode in listOf(mainRequestCode(alarmId), snoozeRequestCode(alarmId))) {
            val pending = PendingIntent.getBroadcast(
                context,
                reqCode,
                Intent(context, StandaloneAlarmReceiver::class.java).apply {
                    action = ACTION_TRIGGER_ALARM
                },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pending != null) {
                am.cancel(pending)
                pending.cancel()
            }
        }
        cancelSnoozeNotification(context, alarmId)
    }

    fun deleteAlarm(context: Context, alarmId: String): List<SeenAlarm> {
        cancelOsPending(context, alarmId)
        val store = AlarmStore(context)
        if (store.getActiveRingingAlarmId() == alarmId) {
            stopRingingUiAndService(context)
        }
        return store.deleteAlarm(alarmId)
    }

    fun toggleAlarmEnabled(context: Context, alarmId: String, enabled: Boolean): List<SeenAlarm> {
        val store = AlarmStore(context)
        val existing = store.getAlarmById(alarmId) ?: return store.loadAlarms()
        val updated = if (enabled) {
            val base = existing.copy(
                enabled = true,
                snoozedUntilMs = null,
                skippedTriggerAtMs = null,
                nextTriggerAtMs = 0L,
            )
            normalizeScheduleFields(base, System.currentTimeMillis())
        } else {
            cancelSnoozeNotification(context, alarmId)
            existing.copy(enabled = false, snoozedUntilMs = null, nextTriggerAtMs = 0L)
        }
        store.upsertAlarm(updated)
        applyScheduleToOs(context, updated)
        return store.loadAlarms()
    }

    fun skipNextOccurrence(context: Context, alarmId: String): List<SeenAlarm> {
        val store = AlarmStore(context)
        val existing = store.getAlarmById(alarmId) ?: return store.loadAlarms()
        val now = System.currentTimeMillis()
        val currentNext = existing.nextTriggerAtMs.takeIf { it > now }
            ?: AlarmTimeCalculator.computeNextClockTriggerMs(existing.hour24, existing.minute, existing.repeatDays, now)
        val updated = normalizeScheduleFields(
            existing.copy(
                enabled = true,
                snoozedUntilMs = null,
                skippedTriggerAtMs = currentNext,
                nextTriggerAtMs = 0L,
            ),
            now,
        )
        store.upsertAlarm(updated)
        applyScheduleToOs(context, updated)
        return store.loadAlarms()
    }

    fun advanceScheduleOnFire(context: Context, alarmId: String, isSnooze: Boolean): SeenAlarm? {
        val store = AlarmStore(context)
        val existing = store.getAlarmById(alarmId) ?: return null
        val now = System.currentTimeMillis()

        val updated = if (isSnooze) {
            existing.copy(snoozedUntilMs = null)
        } else {
            when (existing.kind) {
                AlarmKind.CLOCK -> {
                    if (existing.repeatDays.isEmpty()) {
                        existing.copy(enabled = false, nextTriggerAtMs = 0L, snoozedUntilMs = null, skippedTriggerAtMs = null)
                    } else {
                        val nextMs = AlarmTimeCalculator.computeNextClockTriggerMs(
                            hour24 = existing.hour24,
                            minute = existing.minute,
                            repeatDays = existing.repeatDays,
                            afterMs = now + 60_000L,
                        )
                        existing.copy(enabled = true, nextTriggerAtMs = nextMs, snoozedUntilMs = null, skippedTriggerAtMs = null)
                    }
                }
                AlarmKind.QUICK_TIMER -> {
                    if (existing.timedReminderEnabled) {
                        val nextMs = AlarmTimeCalculator.computeNextQuickTriggerMs(existing.quickMinutes, now)
                        existing.copy(enabled = true, nextTriggerAtMs = nextMs, snoozedUntilMs = null)
                    } else {
                        existing.copy(enabled = false, nextTriggerAtMs = 0L, snoozedUntilMs = null)
                    }
                }
            }
        }
        store.upsertAlarm(updated)
        applyScheduleToOs(context, updated)
        return updated
    }

    fun dismissActiveAlarm(context: Context, alarmId: String?) {
        stopRingingUiAndService(context)
        val id = alarmId ?: return
        val store = AlarmStore(context)
        val existing = store.getAlarmById(id) ?: return
        if (existing.snoozedUntilMs != null) {
            val cleaned = existing.copy(snoozedUntilMs = null)
            store.upsertAlarm(cleaned)
            cancelSnoozeNotification(context, id)
        }
    }

    fun snoozeActiveAlarm(context: Context, alarmId: String?): SeenAlarm? {
        stopRingingUiAndService(context)
        val id = alarmId ?: return null
        val store = AlarmStore(context)
        val existing = store.getAlarmById(id) ?: return null
        val now = System.currentTimeMillis()
        val snoozeAt = now + existing.snoozeMinutes.coerceIn(1, 60) * 60_000L
        val updated = existing.copy(snoozedUntilMs = snoozeAt)
        store.upsertAlarm(updated)
        applyScheduleToOs(context, updated)
        postSnoozedNotification(context, updated, snoozeAt)
        return updated
    }

    fun cancelSnooze(context: Context, alarmId: String): List<SeenAlarm> {
        cancelSnoozeNotification(context, alarmId)
        val store = AlarmStore(context)
        val existing = store.getAlarmById(alarmId) ?: return store.loadAlarms()
        val updated = existing.copy(snoozedUntilMs = null)
        store.upsertAlarm(updated)
        applyScheduleToOs(context, updated)
        return store.loadAlarms()
    }

    fun stopRingingUiAndService(context: Context) {
        CompletionToneManager.stopAll()
        CompletionToneManager.stopVibration(context)
        AlarmStore(context).setActiveRingingAlarmId(null)
        runCatching { context.stopService(Intent(context, AlarmRingService::class.java)) }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(RINGING_NOTIF_ID)
    }

    fun rescheduleAll(context: Context) {
        ensureNotificationChannels(context)
        val store = AlarmStore(context)
        val now = System.currentTimeMillis()
        val all = store.loadAlarms()
        val refreshed = all.map { alarm ->
            val next = if (alarm.enabled || (alarm.snoozedUntilMs ?: 0L) > now) {
                normalizeScheduleFields(alarm, now)
            } else {
                alarm
            }
            applyScheduleToOs(context, next)
            val sn = next.snoozedUntilMs
            if (sn != null && sn > now) {
                postSnoozedNotification(context, next, sn)
            }
            next
        }
        store.saveAlarms(refreshed)
    }

    private fun postSnoozedNotification(context: Context, alarm: SeenAlarm, snoozeUntilMs: Long) {
        ensureNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val untilStr = AlarmTimeCalculator.formatTriggerTime12h(snoozeUntilMs)

        val cancelPending = PendingIntent.getBroadcast(
            context,
            snoozeNotifId(alarm.id),
            Intent(context, StandaloneAlarmReceiver::class.java).apply {
                action = ACTION_CANCEL_SNOOZE
                putExtra(EXTRA_ALARM_ID, alarm.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openPending = PendingIntent.getActivity(
            context,
            snoozeNotifId(alarm.id) + 1,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_SNOOZED)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Snoozed · ${alarm.label}")
            .setContentText("${alarm.tag} · rings again at $untilStr")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(0, "Cancel Snooze", cancelPending)
            .build()

        nm.notify(snoozeNotifId(alarm.id), notif)
    }

    fun postMissedNotification(context: Context, alarm: SeenAlarm) {
        ensureNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val (hm, ampm) = AlarmTimeCalculator.formatTime12h(alarm.hour24, alarm.minute)
        val openPending = PendingIntent.getActivity(
            context,
            snoozeNotifId(alarm.id) + 2,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_SNOOZED)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Missed alarm · $hm $ampm")
            .setContentText("${alarm.label} · ${alarm.tag}")
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .build()
        nm.notify(snoozeNotifId(alarm.id) + 3, notif)
    }

    fun cancelSnoozeNotification(context: Context, alarmId: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(snoozeNotifId(alarmId))
    }
}
