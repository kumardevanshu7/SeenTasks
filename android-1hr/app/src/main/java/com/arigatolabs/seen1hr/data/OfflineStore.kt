package com.arigatolabs.seen1hr.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class StandaloneProfile(
    val displayName: String,
    val identifier: String,
)

sealed interface OfflineFlowMutation {
    data class AddStep(val step: OneHourStep) : OfflineFlowMutation
    data class ToggleStep(val stepId: String, val done: Boolean, val completedAt: String?) : OfflineFlowMutation
    data class DeleteStep(val stepId: String) : OfflineFlowMutation
    data class RemoveBankTitle(val titleLower: String) : OfflineFlowMutation
    data class ClearSteps(val todayKey: String) : OfflineFlowMutation
    data class RolloverDay(val todayKey: String) : OfflineFlowMutation
}

class OfflineStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isStandaloneMode(): Boolean = prefs.getBoolean(KEY_STANDALONE_ACTIVE, false)

    fun setStandaloneMode(active: Boolean) {
        prefs.edit().putBoolean(KEY_STANDALONE_ACTIVE, active).apply()
    }

    fun saveStandaloneProfile(profile: StandaloneProfile) {
        val obj = JSONObject()
            .put("displayName", profile.displayName)
            .put("identifier", profile.identifier)
        prefs.edit().putString(KEY_STANDALONE_PROFILE, obj.toString()).apply()
    }

    fun loadStandaloneProfile(): StandaloneProfile? {
        val raw = prefs.getString(KEY_STANDALONE_PROFILE, null)?.takeIf { it.isNotBlank() } ?: return null
        return try {
            val obj = JSONObject(raw)
            StandaloneProfile(
                displayName = obj.optString("displayName", "Local Focus").ifBlank { "Local Focus" },
                identifier = obj.optString("identifier", "Offline on this phone").ifBlank { "Offline on this phone" },
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearStandaloneProfile() {
        prefs.edit()
            .putBoolean(KEY_STANDALONE_ACTIVE, false)
            .remove(KEY_STANDALONE_PROFILE)
            .apply()
    }

    fun scopeForSync(uid: String): String = "sync_$uid"
    fun scopeForStandalone(): String = "standalone"

    fun saveScopedTimerJson(scopeKey: String, json: String) {
        prefs.edit().putString("timer_$scopeKey", json).apply()
    }

    fun loadScopedTimerJson(scopeKey: String): String? =
        prefs.getString("timer_$scopeKey", null)

    fun saveCachedFlow(scopeKey: String, flow: OneHourFlow) {
        val stepsArr = JSONArray()
        flow.steps.forEach { st -> stepsArr.put(encodeStep(st)) }

        val catsArr = JSONArray()
        flow.categories.forEach { c ->
            catsArr.put(JSONObject().put("id", c.id).put("name", c.name).put("color", c.color))
        }

        val bankArr = JSONArray()
        flow.taskBank.forEach { bankArr.put(it) }

        val obj = JSONObject()
            .put("id", flow.id)
            .put("name", flow.name)
            .put("color", flow.color)
            .put("anyOrder", flow.anyOrder)
            .put("repeat", flow.repeat ?: JSONObject.NULL)
            .put("is1HrWork", flow.is1HrWork)
            .put("dayKey", flow.dayKey ?: JSONObject.NULL)
            .put("steps", stepsArr)
            .put("categories", catsArr)
            .put("taskBank", bankArr)

        prefs.edit().putString("flow_$scopeKey", obj.toString()).apply()
    }

    fun loadCachedFlow(scopeKey: String): OneHourFlow? {
        val raw = prefs.getString("flow_$scopeKey", null)?.takeIf { it.isNotBlank() } ?: return null
        return try {
            val obj = JSONObject(raw)
            val cats = mutableListOf<FlowCategory>()
            val catsArr = obj.optJSONArray("categories") ?: JSONArray()
            for (i in 0 until catsArr.length()) {
                val c = catsArr.optJSONObject(i) ?: continue
                cats.add(
                    FlowCategory(
                        id = c.optString("id", "cat-$i"),
                        name = c.optString("name", "Main"),
                        color = c.optString("color", "amber"),
                    )
                )
            }
            if (cats.isEmpty()) cats.add(FlowCategory("cat-main", "Main", "amber"))

            val steps = mutableListOf<OneHourStep>()
            val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
            for (i in 0 until stepsArr.length()) {
                val s = stepsArr.optJSONObject(i) ?: continue
                steps.add(decodeStep(s, cats.first().id))
            }

            val bank = mutableListOf<String>()
            val bankArr = obj.optJSONArray("taskBank") ?: JSONArray()
            for (i in 0 until bankArr.length()) {
                val t = bankArr.optString(i).trim()
                if (t.isNotEmpty()) bank.add(t)
            }

            OneHourFlow(
                id = obj.optString("id", "local-1hr-flow"),
                name = obj.optString("name", "1 Hr Work"),
                color = obj.optString("color", "amber"),
                steps = steps,
                categories = cats,
                anyOrder = obj.optBoolean("anyOrder", true),
                repeat = if (obj.isNull("repeat")) null else obj.optString("repeat"),
                is1HrWork = obj.optBoolean("is1HrWork", true),
                taskBank = bank,
                dayKey = if (obj.isNull("dayKey")) null else obj.optString("dayKey"),
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveCachedSessions(scopeKey: String, sessions: List<FocusSessionRecord>) {
        val arr = JSONArray()
        sessions.forEach { rec -> arr.put(encodeSession(rec)) }
        prefs.edit().putString("sessions_$scopeKey", arr.toString()).apply()
    }

    fun loadCachedSessions(scopeKey: String): List<FocusSessionRecord> {
        val raw = prefs.getString("sessions_$scopeKey", null)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<FocusSessionRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(decodeSession(obj))
            }
            OneHourRepository.dedupeFocusSessions(list)
        } catch (_: Exception) {
            emptyList()
        }
    }

    // --- Typed Sync Outbox (for Sync with Desktop mode) ---

    fun enqueueFlowMutation(scopeKey: String, op: OfflineFlowMutation) {
        val list = loadFlowMutations(scopeKey).toMutableList()
        list.add(op)
        val arr = JSONArray()
        list.forEach { item -> arr.put(encodeFlowMutation(item)) }
        prefs.edit().putString("outbox_flow_$scopeKey", arr.toString()).apply()
    }

    fun loadFlowMutations(scopeKey: String): List<OfflineFlowMutation> {
        val raw = prefs.getString("outbox_flow_$scopeKey", null)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<OfflineFlowMutation>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                decodeFlowMutation(obj)?.let { out.add(it) }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearFlowMutations(scopeKey: String) {
        prefs.edit().remove("outbox_flow_$scopeKey").apply()
    }

    fun consumeFlowMutationsPrefix(scopeKey: String, count: Int) {
        if (count <= 0) return
        val list = loadFlowMutations(scopeKey)
        if (list.size <= count) {
            clearFlowMutations(scopeKey)
            return
        }
        val remaining = list.drop(count)
        val arr = JSONArray()
        remaining.forEach { item -> arr.put(encodeFlowMutation(item)) }
        prefs.edit().putString("outbox_flow_$scopeKey", arr.toString()).apply()
    }

    fun enqueueSessionUpsert(scopeKey: String, record: FocusSessionRecord) {
        val map = loadPendingSessions(scopeKey).associateBy { it.id }.toMutableMap()
        map[record.id] = record
        val arr = JSONArray()
        map.values.forEach { arr.put(encodeSession(it)) }
        prefs.edit().putString("outbox_sess_$scopeKey", arr.toString()).apply()
    }

    fun loadPendingSessions(scopeKey: String): List<FocusSessionRecord> {
        val raw = prefs.getString("outbox_sess_$scopeKey", null)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<FocusSessionRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(decodeSession(obj))
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun removePendingSession(scopeKey: String, id: String) {
        val remaining = loadPendingSessions(scopeKey).filterNot { it.id == id }
        if (remaining.isEmpty()) {
            prefs.edit().remove("outbox_sess_$scopeKey").apply()
        } else {
            val arr = JSONArray()
            remaining.forEach { arr.put(encodeSession(it)) }
            prefs.edit().putString("outbox_sess_$scopeKey", arr.toString()).apply()
        }
    }

    fun setTimerSyncDirty(scopeKey: String, dirty: Boolean) {
        prefs.edit().putBoolean("outbox_timer_dirty_$scopeKey", dirty).apply()
    }

    fun isTimerSyncDirty(scopeKey: String): Boolean =
        prefs.getBoolean("outbox_timer_dirty_$scopeKey", false)

    fun pendingOutboxCount(scopeKey: String): Int {
        val fCount = loadFlowMutations(scopeKey).size
        val sCount = loadPendingSessions(scopeKey).size
        val tCount = if (isTimerSyncDirty(scopeKey)) 1 else 0
        return fCount + sCount + tCount
    }

    fun applyMutationsToFlow(remote: OneHourFlow, mutations: List<OfflineFlowMutation>): OneHourFlow {
        var cur = remote
        for (op in mutations) {
            cur = when (op) {
                is OfflineFlowMutation.AddStep -> {
                    val exists = cur.steps.any { it.id == op.step.id }
                    val updatedSteps = if (exists) cur.steps else cur.steps + op.step
                    val updatedBank = (listOf(op.step.title) + cur.taskBank)
                        .distinctBy { it.lowercase() }
                        .take(150)
                    cur.copy(
                        steps = updatedSteps,
                        taskBank = updatedBank,
                        dayKey = op.step.dateKey ?: cur.dayKey,
                    )
                }
                is OfflineFlowMutation.ToggleStep -> {
                    cur.copy(
                        steps = cur.steps.map { st ->
                            if (st.id == op.stepId) st.copy(done = op.done, completedAt = op.completedAt) else st
                        }
                    )
                }
                is OfflineFlowMutation.DeleteStep -> {
                    cur.copy(steps = cur.steps.filterNot { it.id == op.stepId })
                }
                is OfflineFlowMutation.RemoveBankTitle -> {
                    cur.copy(taskBank = cur.taskBank.filterNot { it.trim().lowercase() == op.titleLower })
                }
                is OfflineFlowMutation.ClearSteps -> {
                    val mergedBank = (cur.steps.map { it.title } + cur.taskBank)
                        .distinctBy { it.trim().lowercase() }
                        .take(150)
                    cur.copy(
                        steps = emptyList(),
                        taskBank = mergedBank,
                        dayKey = op.todayKey,
                    )
                }
                is OfflineFlowMutation.RolloverDay -> {
                    OneHourRepository.rollOverIfNeeded(cur, op.todayKey).first
                }
            }
        }
        return cur
    }

    private fun encodeStep(st: OneHourStep): JSONObject = JSONObject()
        .put("id", st.id)
        .put("title", st.title)
        .put("done", st.done)
        .put("completedAt", st.completedAt ?: JSONObject.NULL)
        .put("startDate", st.startDate ?: JSONObject.NULL)
        .put("endDate", st.endDate ?: JSONObject.NULL)
        .put("gapDays", st.gapDays ?: JSONObject.NULL)
        .put("daysOfWeek", st.daysOfWeek?.let { JSONArray(it) } ?: JSONObject.NULL)
        .put("categoryId", st.categoryId)
        .put("dateKey", st.dateKey ?: JSONObject.NULL)
        .put("carriedFrom", st.carriedFrom ?: JSONObject.NULL)
        .put("createdAt", st.createdAt ?: JSONObject.NULL)
        .put("isMandatory", st.isMandatory)

    private fun decodeStep(s: JSONObject, fallbackCat: String): OneHourStep {
        val daysArr = s.optJSONArray("daysOfWeek")
        val days = if (daysArr != null && daysArr.length() > 0) {
            (0 until daysArr.length()).map { daysArr.optInt(it) }
        } else null
        return OneHourStep(
            id = s.optString("id"),
            title = s.optString("title", "Focus Task"),
            done = s.optBoolean("done", false),
            completedAt = if (s.isNull("completedAt")) null else s.optString("completedAt"),
            startDate = if (s.isNull("startDate")) null else s.optString("startDate"),
            endDate = if (s.isNull("endDate")) null else s.optString("endDate"),
            gapDays = if (s.isNull("gapDays")) null else s.optInt("gapDays"),
            daysOfWeek = days,
            categoryId = s.optString("categoryId", fallbackCat),
            dateKey = if (s.isNull("dateKey")) null else s.optString("dateKey"),
            carriedFrom = if (s.isNull("carriedFrom")) null else s.optString("carriedFrom"),
            createdAt = if (s.isNull("createdAt")) null else s.optString("createdAt"),
            isMandatory = s.optBoolean("isMandatory", false),
        )
    }

    private fun encodeSession(rec: FocusSessionRecord): JSONObject = JSONObject()
        .put("id", rec.id)
        .put("taskId", rec.taskId ?: JSONObject.NULL)
        .put("taskTitle", rec.taskTitle)
        .put("flowId", rec.flowId ?: JSONObject.NULL)
        .put("mode", rec.mode)
        .put("durationMinutes", rec.durationMinutes)
        .put("extendedMinutes", rec.extendedMinutes)
        .put("totalMinutes", rec.totalMinutes)
        .put("completedAt", rec.completedAt)
        .put("dateKey", rec.dateKey)

    private fun decodeSession(obj: JSONObject): FocusSessionRecord = FocusSessionRecord(
        id = obj.optString("id"),
        taskId = if (obj.isNull("taskId")) null else obj.optString("taskId").takeIf { it.isNotBlank() },
        taskTitle = obj.optString("taskTitle", "1 Hr Deep Work"),
        flowId = if (obj.isNull("flowId")) null else obj.optString("flowId").takeIf { it.isNotBlank() },
        mode = obj.optString("mode", "oneHour"),
        durationMinutes = obj.optInt("durationMinutes", 60),
        extendedMinutes = obj.optInt("extendedMinutes", 0),
        totalMinutes = obj.optInt("totalMinutes", 60),
        completedAt = obj.optString("completedAt", ""),
        dateKey = obj.optString("dateKey", ""),
    )

    private fun encodeFlowMutation(op: OfflineFlowMutation): JSONObject = when (op) {
        is OfflineFlowMutation.AddStep -> JSONObject()
            .put("type", "add_step")
            .put("step", encodeStep(op.step))
        is OfflineFlowMutation.ToggleStep -> JSONObject()
            .put("type", "toggle_step")
            .put("stepId", op.stepId)
            .put("done", op.done)
            .put("completedAt", op.completedAt ?: JSONObject.NULL)
        is OfflineFlowMutation.DeleteStep -> JSONObject()
            .put("type", "delete_step")
            .put("stepId", op.stepId)
        is OfflineFlowMutation.RemoveBankTitle -> JSONObject()
            .put("type", "remove_bank")
            .put("titleLower", op.titleLower)
        is OfflineFlowMutation.ClearSteps -> JSONObject()
            .put("type", "clear_steps")
            .put("todayKey", op.todayKey)
        is OfflineFlowMutation.RolloverDay -> JSONObject()
            .put("type", "rollover_day")
            .put("todayKey", op.todayKey)
    }

    private fun decodeFlowMutation(obj: JSONObject): OfflineFlowMutation? = when (obj.optString("type")) {
        "add_step" -> obj.optJSONObject("step")?.let {
            OfflineFlowMutation.AddStep(decodeStep(it, "cat-main"))
        }
        "toggle_step" -> OfflineFlowMutation.ToggleStep(
            stepId = obj.optString("stepId"),
            done = obj.optBoolean("done", false),
            completedAt = if (obj.isNull("completedAt")) null else obj.optString("completedAt"),
        )
        "delete_step" -> OfflineFlowMutation.DeleteStep(stepId = obj.optString("stepId"))
        "remove_bank" -> OfflineFlowMutation.RemoveBankTitle(titleLower = obj.optString("titleLower"))
        "clear_steps" -> OfflineFlowMutation.ClearSteps(todayKey = obj.optString("todayKey"))
        "rollover_day" -> OfflineFlowMutation.RolloverDay(todayKey = obj.optString("todayKey"))
        else -> null
    }

    companion object {
        private const val PREFS_NAME = "seen_1hr_offline_store"
        private const val KEY_STANDALONE_ACTIVE = "standalone_mode_active"
        private const val KEY_STANDALONE_PROFILE = "standalone_profile_json"

        fun createEmptyFlow(todayKey: String): OneHourFlow = OneHourFlow(
            id = "local-1hr-flow",
            name = "1 Hr Work",
            color = "amber",
            steps = emptyList(),
            categories = listOf(FlowCategory("cat-main", "Main", "amber")),
            anyOrder = true,
            repeat = "daily",
            is1HrWork = true,
            taskBank = emptyList(),
            dayKey = todayKey,
        )
    }
}
