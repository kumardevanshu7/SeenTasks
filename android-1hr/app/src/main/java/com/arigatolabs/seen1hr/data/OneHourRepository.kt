package com.arigatolabs.seen1hr.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class OneHourRepository(private val httpClient: OkHttpClient) {
    private fun baseUrl(session: PairedSession): String =
        "https://firestore.googleapis.com/v1/projects/${session.projectId}/databases/(default)/documents/users/${session.uid}"

    fun todayDateKey(): String = LocalDate.now().toString()

    suspend fun fetchOrCreateOneHourFlow(session: PairedSession, idToken: String): Result<OneHourFlow> {
        return withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("${baseUrl(session)}/followFlows?pageSize=100")
                    .header("Authorization", "Bearer $idToken")
                    .get()
                    .build()

                val docs = mutableListOf<OneHourFlow>()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Flows fetch failed (${resp.code})"))
                    }
                    val root = JSONObject(raw)
                    val arr = root.optJSONArray("documents") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val docObj = arr.optJSONObject(i) ?: continue
                        val id = FirestoreCodec.docIdFromName(docObj.optString("name"))
                        if (id.isBlank()) continue
                        val decoded = FirestoreCodec.decodeDocumentFields(docObj)
                        docs.add(parseFlow(id, decoded))
                    }
                }

                val existing = docs.firstOrNull { is1HrWorkFlow(it) }
                if (existing != null) {
                    return@withContext Result.success(existing)
                }

                // Auto-create the user's "1 Hr Work" flow on first open if none exists
                val newId = UUID.randomUUID().toString()
                val created = OneHourFlow(
                    id = newId,
                    name = "1 Hr Work",
                    color = "amber",
                    steps = emptyList(),
                    categories = listOf(FlowCategory("cat-main", "Main", "amber")),
                    anyOrder = true,
                    repeat = "daily",
                    is1HrWork = true,
                    taskBank = emptyList(),
                    dayKey = todayDateKey(),
                )
                createFlowDoc(session, idToken, created)
                Result.success(created)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun saveOneHourStepsAndBank(
        session: PairedSession,
        idToken: String,
        flow: OneHourFlow,
    ): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val url = "${baseUrl(session)}/followFlows/${flow.id}" +
                    "?updateMask.fieldPaths=steps" +
                    "&updateMask.fieldPaths=taskBank" +
                    "&updateMask.fieldPaths=dayKey" +
                    "&updateMask.fieldPaths=is1HrWork" +
                    "&updateMask.fieldPaths=repeat" +
                    "&updateMask.fieldPaths=anyOrder" +
                    "&updateMask.fieldPaths=name"

                val payload = FirestoreCodec.encodeDocument(
                    mapOf(
                        "name" to "1 Hr Work",
                        "is1HrWork" to true,
                        "repeat" to "daily",
                        "anyOrder" to true,
                        "dayKey" to (flow.dayKey ?: todayDateKey()),
                        "taskBank" to flow.taskBank.take(150),
                        "steps" to flow.steps.map { step -> stepToMap(step) },
                    )
                )

                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $idToken")
                    .patch(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Save flow failed (${resp.code})")
                        )
                    }
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun fetchOneHourSessions(session: PairedSession, idToken: String): Result<List<FocusSessionRecord>> {
        return withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("${baseUrl(session)}/focusSessions?pageSize=100")
                    .header("Authorization", "Bearer $idToken")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Sessions fetch failed (${resp.code})")
                        )
                    }
                    val root = JSONObject(raw)
                    val arr = root.optJSONArray("documents") ?: JSONArray()
                    val list = mutableListOf<FocusSessionRecord>()
                    for (i in 0 until arr.length()) {
                        val docObj = arr.optJSONObject(i) ?: continue
                        val decoded = FirestoreCodec.decodeDocumentFields(docObj)
                        val id = decoded.optString("id").ifBlank { FirestoreCodec.docIdFromName(docObj.optString("name")) }
                        if (id.isBlank()) continue
                        val mode = decoded.optString("mode", "oneHour")
                        if (mode != "oneHour") continue
                        list.add(
                            FocusSessionRecord(
                                id = id,
                                taskId = decoded.optString("taskId").takeIf { it.isNotBlank() && it != "null" },
                                taskTitle = decoded.optString("taskTitle", "1 Hr Deep Work").ifBlank { "1 Hr Deep Work" },
                                flowId = decoded.optString("flowId").takeIf { it.isNotBlank() && it != "null" },
                                mode = mode,
                                durationMinutes = decoded.optInt("durationMinutes", 60),
                                extendedMinutes = decoded.optInt("extendedMinutes", 0),
                                totalMinutes = decoded.optInt("totalMinutes", 60),
                                completedAt = decoded.optString("completedAt", ""),
                                dateKey = decoded.optString("dateKey", todayDateKey()),
                            )
                        )
                    }
                    Result.success(list.sortedByDescending { it.completedAt })
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun upsertFocusSession(
        session: PairedSession,
        idToken: String,
        record: FocusSessionRecord,
    ): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val url = "${baseUrl(session)}/focusSessions/${record.id}"
                val fields = JSONObject().apply {
                    put("id", FirestoreCodec.encodeValue(record.id))
                    put("taskId", FirestoreCodec.encodeValue(record.taskId))
                    put("taskTitle", FirestoreCodec.encodeValue(record.taskTitle))
                    put("flowId", FirestoreCodec.encodeValue(record.flowId))
                    put("mode", FirestoreCodec.encodeValue(record.mode))
                    put("durationMinutes", FirestoreCodec.encodeValue(record.durationMinutes))
                    put("extendedMinutes", FirestoreCodec.encodeValue(record.extendedMinutes))
                    put("totalMinutes", FirestoreCodec.encodeValue(record.totalMinutes))
                    put("completedAt", FirestoreCodec.encodeValue(record.completedAt))
                    put("dateKey", FirestoreCodec.encodeValue(record.dateKey))
                    put("updatedAt", JSONObject().put("timestampValue", Instant.now().toString()))
                }
                val body = JSONObject().put("fields", fields)
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $idToken")
                    .patch(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Save session failed (${resp.code})")
                        )
                    }
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun createFlowDoc(session: PairedSession, idToken: String, flow: OneHourFlow) {
        val url = "${baseUrl(session)}/followFlows/${flow.id}"
        val payload = FirestoreCodec.encodeDocument(
            mapOf(
                "name" to flow.name,
                "color" to flow.color,
                "steps" to emptyList<Any>(),
                "categories" to flow.categories.map {
                    mapOf("id" to it.id, "name" to it.name, "color" to it.color)
                },
                "anyOrder" to flow.anyOrder,
                "repeat" to flow.repeat,
                "is1HrWork" to true,
                "taskBank" to emptyList<String>(),
                "dayKey" to flow.dayKey,
                "startDate" to flow.dayKey,
                "endDate" to null,
                "labelIds" to emptyList<String>(),
                "reports" to emptyList<Any>(),
                "achievements" to emptyList<Any>(),
                "createdAt" to Instant.now().toString(),
            )
        )
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $idToken")
            .patch(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(req).execute().close()
    }

    private fun parseFlow(id: String, json: JSONObject): OneHourFlow {
        val catsArr = json.optJSONArray("categories") ?: JSONArray()
        val categories = mutableListOf<FlowCategory>()
        for (i in 0 until catsArr.length()) {
            val c = catsArr.optJSONObject(i) ?: continue
            val cid = c.optString("id").ifBlank { "cat-$i" }
            categories.add(
                FlowCategory(
                    id = cid,
                    name = c.optString("name", "Main"),
                    color = c.optString("color", "amber"),
                )
            )
        }
        if (categories.isEmpty()) {
            categories.add(FlowCategory("cat-main", "Main", "amber"))
        }

        val stepsArr = json.optJSONArray("steps") ?: JSONArray()
        val steps = mutableListOf<OneHourStep>()
        for (i in 0 until stepsArr.length()) {
            val s = stepsArr.optJSONObject(i) ?: continue
            val daysArr = s.optJSONArray("daysOfWeek")
            val days = if (daysArr != null && daysArr.length() > 0) {
                (0 until daysArr.length()).mapNotNull { idx ->
                    val n = daysArr.optInt(idx, -1)
                    if (n in 0..6) n else null
                }
            } else null

            val gapRaw = s.opt("gapDays")
            val gapDays = when (gapRaw) {
                is Number -> gapRaw.toInt().takeIf { it > 0 }
                is String -> gapRaw.toIntOrNull()?.takeIf { it > 0 }
                else -> null
            }

            steps.add(
                OneHourStep(
                    id = s.optString("id").ifBlank { "step-$i" },
                    title = s.optString("title", "Focus Task").trim().ifBlank { "Focus Task" },
                    done = s.optBoolean("done", false),
                    completedAt = s.optString("completedAt").takeIf { it.isNotBlank() && it != "null" },
                    startDate = s.optString("startDate").takeIf { it.isNotBlank() && it != "null" },
                    endDate = s.optString("endDate").takeIf { it.isNotBlank() && it != "null" },
                    gapDays = gapDays,
                    daysOfWeek = days,
                    categoryId = s.optString("categoryId").ifBlank { categories.first().id },
                    dateKey = s.optString("dateKey").takeIf { it.isNotBlank() && it != "null" },
                    isMandatory = s.optBoolean("isMandatory", false),
                )
            )
        }

        val bankArr = json.optJSONArray("taskBank") ?: JSONArray()
        val taskBank = linkedSetOf<String>()
        for (i in 0 until bankArr.length()) {
            val item = bankArr.opt(i)
            val title = when (item) {
                is String -> item.trim()
                is JSONObject -> item.optString("title").trim()
                else -> ""
            }
            if (title.isNotBlank()) taskBank.add(title)
        }

        return OneHourFlow(
            id = id,
            name = json.optString("name", "Flow"),
            color = json.optString("color", "amber"),
            steps = steps,
            categories = categories,
            anyOrder = json.optBoolean("anyOrder", false),
            repeat = json.optString("repeat").takeIf { it.isNotBlank() && it != "null" },
            is1HrWork = json.optBoolean("is1HrWork", false),
            taskBank = taskBank.toList(),
            dayKey = json.optString("dayKey").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    private fun stepToMap(step: OneHourStep): Map<String, Any?> = mapOf(
        "id" to step.id,
        "title" to step.title,
        "done" to step.done,
        "completedAt" to step.completedAt,
        "startDate" to step.startDate,
        "endDate" to step.endDate,
        "gapDays" to step.gapDays,
        "daysOfWeek" to step.daysOfWeek,
        "categoryId" to step.categoryId,
        "dateKey" to step.dateKey,
        "isMandatory" to step.isMandatory,
    )

    companion object {
        fun is1HrWorkFlow(flow: OneHourFlow): Boolean {
            if (flow.is1HrWork) return true
            val normalized = flow.name.trim().lowercase().replace(Regex("\\s+"), " ")
            return normalized == "1 hr work" || normalized == "1hr work" || normalized == "1 hour work"
        }

        fun activeStepsToday(flow: OneHourFlow, today: String): List<OneHourStep> =
            flow.steps.filter { it.dateKey == today || it.dateKey == null || !it.done }
    }
}
