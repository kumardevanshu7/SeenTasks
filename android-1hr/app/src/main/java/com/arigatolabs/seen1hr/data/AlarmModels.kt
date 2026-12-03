package com.arigatolabs.seen1hr.data

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.math.abs

enum class AlarmKind {
    CLOCK,
    QUICK_TIMER,
}

data class SeenAlarm(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "Morning Alarm",
    val tag: String = "Wake Up",
    val kind: AlarmKind = AlarmKind.CLOCK,
    val hour24: Int = 7,
    val minute: Int = 0,
    /** ISO day-of-week values: 1 = Monday .. 7 = Sunday; empty = one-time */
    val repeatDays: Set<Int> = emptySet(),
    val quickMinutes: Int = 25,
    val timedReminderEnabled: Boolean = false,
    val enabled: Boolean = true,
    val nextTriggerAtMs: Long = 0L,
    val snoozedUntilMs: Long? = null,
    val skippedTriggerAtMs: Long? = null,
    val snoozeEnabled: Boolean = true,
    val snoozeMinutes: Int = 5,
    val gradualVolume: Boolean = true,
    val vibrate: Boolean = true,
    val toneId: String = "morning_surge",
    val customToneUri: String? = null,
    val customToneTitle: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

object AlarmTimeCalculator {
    val defaultTags = listOf("Wake Up", "Focus", "Study", "Work", "Break", "Sport")

    private val shortDayNames = mapOf(
        1 to "Mon",
        2 to "Tue",
        3 to "Wed",
        4 to "Thu",
        5 to "Fri",
        6 to "Sat",
        7 to "Sun",
    )

    fun computeNextClockTriggerMs(
        hour24: Int,
        minute: Int,
        repeatDays: Set<Int>,
        afterMs: Long = System.currentTimeMillis(),
        skippedTriggerMs: Long? = null,
    ): Long {
        val zone = ZoneId.systemDefault()
        val nowZdt = Instant.ofEpochMilli(afterMs).atZone(zone)
        var candidate: ZonedDateTime = nowZdt
            .withHour(hour24.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)

        if (candidate.toInstant().toEpochMilli() <= afterMs + 1_000L) {
            candidate = candidate.plusDays(1)
        }

        if (repeatDays.isEmpty()) {
            val ms = candidate.toInstant().toEpochMilli()
            if (skippedTriggerMs != null && abs(ms - skippedTriggerMs) < 60_000L) {
                return candidate.plusDays(1).toInstant().toEpochMilli()
            }
            return ms
        }

        for (offset in 0..14) {
            val probe = candidate.plusDays(offset.toLong())
            if (probe.dayOfWeek.value in repeatDays) {
                val ms = probe.toInstant().toEpochMilli()
                if (skippedTriggerMs != null && abs(ms - skippedTriggerMs) < 60_000L) {
                    continue
                }
                return ms
            }
        }
        return candidate.toInstant().toEpochMilli()
    }

    fun computeNextQuickTriggerMs(
        minutes: Int,
        afterMs: Long = System.currentTimeMillis(),
    ): Long = afterMs + minutes.coerceIn(1, 720) * 60_000L

    fun effectiveNextTriggerMs(
        alarm: SeenAlarm,
        nowMs: Long = System.currentTimeMillis(),
    ): Long? {
        val snooze = alarm.snoozedUntilMs
        if (snooze != null && snooze > nowMs + 500L) {
            return snooze
        }
        if (!alarm.enabled) return null
        if (alarm.kind == AlarmKind.QUICK_TIMER) {
            return if (alarm.nextTriggerAtMs > nowMs + 500L) alarm.nextTriggerAtMs else null
        }
        if (alarm.nextTriggerAtMs > nowMs + 500L) {
            val skipped = alarm.skippedTriggerAtMs
            if (skipped == null || abs(alarm.nextTriggerAtMs - skipped) >= 60_000L) {
                return alarm.nextTriggerAtMs
            }
        }
        return computeNextClockTriggerMs(
            hour24 = alarm.hour24,
            minute = alarm.minute,
            repeatDays = alarm.repeatDays,
            afterMs = nowMs,
            skippedTriggerMs = alarm.skippedTriggerAtMs,
        )
    }

    fun formatTime12h(hour24: Int, minute: Int): Pair<String, String> {
        val h24 = hour24.coerceIn(0, 23)
        val min = minute.coerceIn(0, 59)
        val period = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return "%02d:%02d".format(h12, min) to period
    }

    fun formatTriggerTime12h(triggerAtMs: Long): String {
        val zdt = Instant.ofEpochMilli(triggerAtMs).atZone(ZoneId.systemDefault())
        val (hm, ampm) = formatTime12h(zdt.hour, zdt.minute)
        return "$hm $ampm"
    }

    fun formatCountdown(diffMs: Long): String {
        val totalSec = (diffMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            "%02d:%02d:%02d".format(hours, mins, secs)
        } else {
            "%02d:%02d".format(mins, secs)
        }
    }

    fun formatRepeatSummary(alarm: SeenAlarm): String {
        if (alarm.kind == AlarmKind.QUICK_TIMER) {
            return if (alarm.timedReminderEnabled) {
                "Reminds every ${alarm.quickMinutes}m"
            } else {
                "Quick ${alarm.quickMinutes}m timer alarm"
            }
        }
        val days = alarm.repeatDays
        return when {
            days.isEmpty() -> "Once"
            days.size == 7 -> "Every day"
            days == setOf(1, 2, 3, 4, 5) -> "Weekdays"
            days == setOf(6, 7) -> "Weekends"
            else -> listOf(1, 2, 3, 4, 5, 6, 7)
                .filter { it in days }
                .mapNotNull { shortDayNames[it] }
                .joinToString(", ")
        }
    }
}
