package com.arigatolabs.seen1hr.data

import org.json.JSONObject

object TimerPersistence {
    fun encode(state: TimerUiState): String {
        val pausedObj = JSONObject()
        state.pausedTasks.forEach { (id, pt) ->
            pausedObj.put(
                id,
                JSONObject()
                    .put("taskId", pt.taskId)
                    .put("taskTitle", pt.taskTitle)
                    .put("secondsLeft", pt.secondsLeft)
                    .put("durationSeconds", pt.durationSeconds)
                    .put("mode", pt.mode)
                    .put("flowId", pt.flowId ?: JSONObject.NULL)
                    .put("extendedMinutes", pt.extendedMinutes)
            )
        }
        return JSONObject()
            .put("active", state.active)
            .put("running", state.running)
            .put("paused", state.paused)
            .put("completed", state.completed)
            .put("mode", state.mode)
            .put("durationSeconds", state.durationSeconds)
            .put("extendedMinutes", state.extendedMinutes)
            .put("secondsLeft", state.secondsLeft)
            .put("endTimeMs", state.endTimeMs ?: JSONObject.NULL)
            .put("taskId", state.taskId ?: JSONObject.NULL)
            .put("taskTitle", state.taskTitle)
            .put("flowId", state.flowId ?: JSONObject.NULL)
            .put("sessionId", state.sessionId ?: JSONObject.NULL)
            .put("hasExtended", state.hasExtended)
            .put("pausedTasks", pausedObj)
            .toString()
    }

    fun decode(raw: String?): TimerUiState {
        if (raw.isNullOrBlank()) return TimerUiState()
        return try {
            val obj = JSONObject(raw)
            val pausedMap = linkedMapOf<String, PausedTaskTimer>()
            val pausedObj = obj.optJSONObject("pausedTasks")
            if (pausedObj != null) {
                val keys = pausedObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = pausedObj.optJSONObject(key) ?: continue
                    val tid = item.optString("taskId", key)
                    val durSec = item.optInt("durationSeconds", item.optInt("durationMinutes", 60) * 60)
                        .coerceIn(60, 14_400)
                    pausedMap[key] = PausedTaskTimer(
                        taskId = tid,
                        taskTitle = item.optString("taskTitle", "1 Hr Work"),
                        secondsLeft = item.optInt("secondsLeft", durSec).coerceAtLeast(1),
                        durationSeconds = durSec,
                        mode = item.optString("mode", "oneHour"),
                        flowId = if (item.isNull("flowId")) null else item.optString("flowId").takeIf { it.isNotBlank() },
                        extendedMinutes = item.optInt("extendedMinutes", 0).coerceAtLeast(0),
                    )
                }
            }
            val running = obj.optBoolean("running", false)
            val endTime = if (obj.isNull("endTimeMs")) null else obj.optLong("endTimeMs")
            val durSec = obj.optInt("durationSeconds", obj.optInt("durationMinutes", 60) * 60)
                .coerceIn(60, 14_400)
            val rawSecLeft = obj.optInt("secondsLeft", durSec).coerceAtLeast(0)
            val effectiveLeft = if (running && endTime != null) {
                ((endTime - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
            } else {
                rawSecLeft
            }
            TimerUiState(
                active = obj.optBoolean("active", running || obj.optBoolean("paused", false)),
                running = running && effectiveLeft > 0,
                paused = obj.optBoolean("paused", false),
                completed = obj.optBoolean("completed", false) || (running && effectiveLeft == 0),
                mode = obj.optString("mode", "oneHour"),
                durationSeconds = durSec,
                extendedMinutes = obj.optInt("extendedMinutes", 0).coerceAtLeast(0),
                secondsLeft = effectiveLeft,
                endTimeMs = if (running && effectiveLeft > 0) endTime else null,
                taskId = if (obj.isNull("taskId")) null else obj.optString("taskId").takeIf { it.isNotBlank() },
                taskTitle = obj.optString("taskTitle", "1 Hr Deep Work").ifBlank { "1 Hr Deep Work" },
                flowId = if (obj.isNull("flowId")) null else obj.optString("flowId").takeIf { it.isNotBlank() },
                sessionId = if (obj.isNull("sessionId")) null else obj.optString("sessionId").takeIf { it.isNotBlank() },
                hasExtended = obj.optBoolean("hasExtended", obj.optInt("extendedMinutes", 0) > 0),
                pausedTasks = pausedMap,
            )
        } catch (_: Exception) {
            TimerUiState()
        }
    }
}
