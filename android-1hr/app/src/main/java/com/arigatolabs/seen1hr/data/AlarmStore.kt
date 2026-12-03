package com.arigatolabs.seen1hr.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class AlarmStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAlarms(): List<SeenAlarm> {
        val raw = prefs.getString(KEY_ALARMS_JSON, null)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<SeenAlarm>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(decodeAlarm(obj))
            }
            list.sortedWith(
                compareBy<SeenAlarm> { it.kind != AlarmKind.QUICK_TIMER }
                    .thenBy { it.hour24 }
                    .thenBy { it.minute }
                    .thenBy { it.createdAtMs }
            )
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAlarms(alarms: List<SeenAlarm>) {
        val arr = JSONArray()
        alarms.forEach { arr.put(encodeAlarm(it)) }
        prefs.edit().putString(KEY_ALARMS_JSON, arr.toString()).apply()
    }

    fun getAlarmById(id: String): SeenAlarm? = loadAlarms().firstOrNull { it.id == id }

    fun upsertAlarm(alarm: SeenAlarm): List<SeenAlarm> {
        val existing = loadAlarms().filterNot { it.id == alarm.id }
        val updated = (existing + alarm).sortedWith(
            compareBy<SeenAlarm> { it.kind != AlarmKind.QUICK_TIMER }
                .thenBy { it.hour24 }
                .thenBy { it.minute }
                .thenBy { it.createdAtMs }
        )
        saveAlarms(updated)
        return updated
    }

    fun deleteAlarm(id: String): List<SeenAlarm> {
        val updated = loadAlarms().filterNot { it.id == id }
        saveAlarms(updated)
        return updated
    }

    fun loadTags(): List<String> {
        val raw = prefs.getString(KEY_CUSTOM_TAGS, null)?.takeIf { it.isNotBlank() }
        val custom = if (raw != null) {
            try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        return (AlarmTimeCalculator.defaultTags + custom).distinctBy { it.lowercase() }
    }

    fun addCustomTag(tag: String): List<String> {
        val clean = tag.trim().take(24)
        if (clean.isEmpty()) return loadTags()
        val raw = prefs.getString(KEY_CUSTOM_TAGS, null)
        val existingCustom = if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        val combined = (existingCustom + clean).distinctBy { it.lowercase() }
        val arr = JSONArray()
        combined.forEach { arr.put(it) }
        prefs.edit().putString(KEY_CUSTOM_TAGS, arr.toString()).apply()
        return loadTags()
    }

    fun removeCustomTag(tag: String): List<String> {
        val raw = prefs.getString(KEY_CUSTOM_TAGS, null) ?: return loadTags()
        val remaining = try {
            val arr = JSONArray(raw)
            (0 until arr.length())
                .mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
                .filterNot { it.equals(tag, ignoreCase = true) }
        } catch (_: Exception) {
            emptyList()
        }
        val out = JSONArray()
        remaining.forEach { out.put(it) }
        prefs.edit().putString(KEY_CUSTOM_TAGS, out.toString()).apply()
        return loadTags()
    }

    fun setActiveRingingAlarmId(id: String?) {
        prefs.edit().apply {
            if (id.isNullOrBlank()) remove(KEY_ACTIVE_RINGING_ID)
            else putString(KEY_ACTIVE_RINGING_ID, id)
        }.apply()
    }

    fun getActiveRingingAlarmId(): String? =
        prefs.getString(KEY_ACTIVE_RINGING_ID, null)?.takeIf { it.isNotBlank() }

    private fun encodeAlarm(a: SeenAlarm): JSONObject {
        val daysArr = JSONArray()
        a.repeatDays.sorted().forEach { daysArr.put(it) }
        return JSONObject()
            .put("id", a.id)
            .put("label", a.label)
            .put("tag", a.tag)
            .put("kind", a.kind.name)
            .put("hour24", a.hour24)
            .put("minute", a.minute)
            .put("repeatDays", daysArr)
            .put("quickMinutes", a.quickMinutes)
            .put("timedReminderEnabled", a.timedReminderEnabled)
            .put("enabled", a.enabled)
            .put("nextTriggerAtMs", a.nextTriggerAtMs)
            .put("snoozedUntilMs", a.snoozedUntilMs ?: JSONObject.NULL)
            .put("skippedTriggerAtMs", a.skippedTriggerAtMs ?: JSONObject.NULL)
            .put("snoozeEnabled", a.snoozeEnabled)
            .put("snoozeMinutes", a.snoozeMinutes)
            .put("gradualVolume", a.gradualVolume)
            .put("vibrate", a.vibrate)
            .put("toneId", a.toneId)
            .put("customToneUri", a.customToneUri ?: JSONObject.NULL)
            .put("customToneTitle", a.customToneTitle ?: JSONObject.NULL)
            .put("createdAtMs", a.createdAtMs)
    }

    private fun decodeAlarm(obj: JSONObject): SeenAlarm {
        val daysArr = obj.optJSONArray("repeatDays") ?: JSONArray()
        val days = buildSet {
            for (i in 0 until daysArr.length()) {
                val d = daysArr.optInt(i, -1)
                if (d in 1..7) add(d)
            }
        }
        val kind = runCatching {
            AlarmKind.valueOf(obj.optString("kind", AlarmKind.CLOCK.name))
        }.getOrDefault(AlarmKind.CLOCK)

        return SeenAlarm(
            id = obj.optString("id"),
            label = obj.optString("label", "Morning Alarm").ifBlank { "Morning Alarm" },
            tag = obj.optString("tag", "Wake Up").ifBlank { "Wake Up" },
            kind = kind,
            hour24 = obj.optInt("hour24", 7).coerceIn(0, 23),
            minute = obj.optInt("minute", 0).coerceIn(0, 59),
            repeatDays = days,
            quickMinutes = obj.optInt("quickMinutes", 25).coerceIn(1, 720),
            timedReminderEnabled = obj.optBoolean("timedReminderEnabled", false),
            enabled = obj.optBoolean("enabled", true),
            nextTriggerAtMs = obj.optLong("nextTriggerAtMs", 0L),
            snoozedUntilMs = if (obj.isNull("snoozedUntilMs")) null else obj.optLong("snoozedUntilMs").takeIf { it > 0L },
            skippedTriggerAtMs = if (obj.isNull("skippedTriggerAtMs")) null else obj.optLong("skippedTriggerAtMs").takeIf { it > 0L },
            snoozeEnabled = obj.optBoolean("snoozeEnabled", true),
            snoozeMinutes = obj.optInt("snoozeMinutes", 5).coerceIn(1, 60),
            gradualVolume = obj.optBoolean("gradualVolume", true),
            vibrate = obj.optBoolean("vibrate", true),
            toneId = obj.optString("toneId", "morning_surge").ifBlank { "morning_surge" },
            customToneUri = if (obj.isNull("customToneUri")) null else obj.optString("customToneUri").takeIf { it.isNotBlank() },
            customToneTitle = if (obj.isNull("customToneTitle")) null else obj.optString("customToneTitle").takeIf { it.isNotBlank() },
            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
        )
    }

    companion object {
        private const val PREFS_NAME = "seen_alarm_store"
        private const val KEY_ALARMS_JSON = "alarms_json"
        private const val KEY_CUSTOM_TAGS = "custom_tags_json"
        private const val KEY_ACTIVE_RINGING_ID = "active_ringing_id"
    }
}
