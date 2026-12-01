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
                    .put("durationMinutes", pt.durationMinutes)
            )
        }
        return JSONObject()
            .put("running", state.running)
            .put("paused", state.paused)
            .put("completed", state.completed)
            .put("durationMinutes", state.durationMinutes)
            .put("extendedMinutes", state.extendedMinutes)
            .put("secondsLeft", state.secondsLeft)
            .put("endTimeMs", state.endTimeMs ?: JSONObject.NULL)
            .put("taskId", state.taskId ?: JSONObject.NULL)
            .put("taskTitle", state.taskTitle)
            .put("flowId", state.flowId ?: JSONObject.NULL)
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
                    pausedMap[key] = PausedTaskTimer(
                        taskId = tid,
                        taskTitle = item.optString("taskTitle", "1 Hr Work"),
                        secondsLeft = item.optInt("secondsLeft", 3600).coerceAtLeast(1),
                        durationMinutes = item.optInt("durationMinutes", 60).coerceIn(1, 240),
                    )
                }
            }
            val running = obj.optBoolean("running", false)
            val endTime = if (obj.isNull("endTimeMs")) null else obj.optLong("endTimeMs")
            val durationMin = obj.optInt("durationMinutes", 60).coerceIn(1, 240)
            val rawSecLeft = obj.optInt("secondsLeft", durationMin * 60).coerceAtLeast(0)
            val effectiveLeft = if (running && endTime != null) {
                ((endTime - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
            } else {
                rawSecLeft
            }
            TimerUiState(
                running = running && effectiveLeft > 0,
                paused = obj.optBoolean("paused", false),
                completed = obj.optBoolean("completed", false) || (running && effectiveLeft == 0),
                durationMinutes = durationMin,
                extendedMinutes = obj.optInt("extendedMinutes", 0).coerceAtLeast(0),
                secondsLeft = effectiveLeft,
                endTimeMs = if (running && effectiveLeft > 0) endTime else null,
                taskId = if (obj.isNull("taskId")) null else obj.optString("taskId").takeIf { it.isNotBlank() },
                taskTitle = obj.optString("taskTitle", "1 Hr Deep Work").ifBlank { "1 Hr Deep Work" },
                flowId = if (obj.isNull("flowId")) null else obj.optString("flowId").takeIf { it.isNotBlank() },
                pausedTasks = pausedMap,
            )
        } catch (_: Exception) {
            TimerUiState()
        }
    }
}
