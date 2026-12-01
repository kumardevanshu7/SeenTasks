package com.arigatolabs.seen1hr.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

class AuthPairingManager(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val androidClientId: String by lazy {
        val existing = prefs.getString("androidClientId", null)
        if (!existing.isNullOrBlank()) existing
        else {
            val fresh = "android_${UUID.randomUUID().toString().take(12)}"
            prefs.edit().putString("androidClientId", fresh).apply()
            fresh
        }
    }

    fun getLastRemoteTimerUpdateTime(): String =
        prefs.getString("lastRemoteTimerUpdateTime", "") ?: ""

    fun setLastRemoteTimerUpdateTime(updateTime: String) {
        prefs.edit().putString("lastRemoteTimerUpdateTime", updateTime).apply()
    }

    fun getLastLaunchedVersionCode(): Int =
        prefs.getInt("lastLaunchedVersionCode", 0)

    fun setLastLaunchedVersionCode(code: Int) {
        prefs.edit().putInt("lastLaunchedVersionCode", code).apply()
    }

    fun loadSession(): PairedSession? {
        val uid = prefs.getString("uid", null)?.takeIf { it.isNotBlank() } ?: return null
        val hash = prefs.getString("pairingHash", null)?.takeIf { it.isNotBlank() } ?: return null
        val rt = prefs.getString("refreshToken", null)?.takeIf { it.isNotBlank() } ?: return null
        val apiKey = prefs.getString("apiKey", null)?.takeIf { it.isNotBlank() } ?: return null
        val projectId = prefs.getString("projectId", null)?.takeIf { it.isNotBlank() } ?: return null
        val digest = prefs.getString("hashDigest", null)?.takeIf { it.isNotBlank() } ?: sha256Hex(hash)
        return PairedSession(
            uid = uid,
            email = prefs.getString("email", "") ?: "",
            displayName = prefs.getString("displayName", "") ?: "",
            pairingHash = hash,
            hashDigest = digest,
            refreshToken = rt,
            apiKey = apiKey,
            projectId = projectId,
            siteUrl = prefs.getString("siteUrl", null)
                ?.takeIf {
                    it.isNotBlank() &&
                        it != "https://seentasks.vercel.app" &&
                        it != "https://seen-task.vercel.app"
                }
                ?: "https://seen-tasks.vercel.app",
        )
    }

    fun saveSession(session: PairedSession) {
        prefs.edit()
            .putString("uid", session.uid)
            .putString("email", session.email)
            .putString("displayName", session.displayName)
            .putString("pairingHash", session.pairingHash)
            .putString("hashDigest", session.hashDigest)
            .putString("refreshToken", session.refreshToken)
            .putString("apiKey", session.apiKey)
            .putString("projectId", session.projectId)
            .putString("siteUrl", session.siteUrl)
            .remove("lastRemoteTimerUpdateTime")
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove("uid")
            .remove("email")
            .remove("displayName")
            .remove("pairingHash")
            .remove("hashDigest")
            .remove("refreshToken")
            .remove("apiKey")
            .remove("projectId")
            .remove("siteUrl")
            .remove("cachedIdToken")
            .remove("idTokenExpiryMs")
            .remove("lastRemoteTimerUpdateTime")
            .apply()
    }

    fun loadTimerStateJson(): String? = prefs.getString("timerStateJson", null)

    fun saveTimerStateJson(json: String) {
        prefs.edit().putString("timerStateJson", json).apply()
    }

    fun parsePairingInput(rawInput: String): Result<PairedSession> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Pairing code is empty."))
        }

        val jsonText = decodeToJsonString(trimmed)
            ?: return Result.failure(
                IllegalArgumentException(
                    if (trimmed.startsWith("st1hr_")) {
                        "Hash alone cannot sign in — scan the QR code or use 'Copy code' on Sep 1 hr."
                    } else {
                        "Unrecognized QR or pairing code. Create a fresh QR in SeenTasks -> Sep 1 hr."
                    }
                )
            )

        return try {
            val obj = JSONObject(jsonText)
            val uid = obj.optString("u").ifBlank { obj.optString("uid") }.trim()
            val hash = obj.optString("h").ifBlank { obj.optString("hash") }.trim()
            val rt = obj.optString("r").ifBlank { obj.optString("rt") }.trim()
            val apiKey = obj.optString("k").ifBlank { obj.optString("apiKey") }.trim()
            val projectId = obj.optString("p").ifBlank { obj.optString("projectId") }.trim()
            val email = obj.optString("e").ifBlank { obj.optString("email") }.trim()
            val name = obj.optString("n").ifBlank { obj.optString("name") }.trim()
            val rawSiteUrl = obj.optString("s").ifBlank { obj.optString("siteUrl") }.trim()
            val siteUrl = if (
                (rawSiteUrl.startsWith("https://") || rawSiteUrl.startsWith("http://")) &&
                rawSiteUrl != "https://seentasks.vercel.app" &&
                rawSiteUrl != "https://seen-task.vercel.app"
            ) {
                rawSiteUrl
            } else {
                "https://seen-tasks.vercel.app"
            }

            if (uid.isEmpty() || hash.isEmpty() || rt.isEmpty() || apiKey.isEmpty() || projectId.isEmpty()) {
                return Result.failure(
                    IllegalArgumentException("QR code is missing Firebase account details. Regenerate on Sep 1 hr.")
                )
            }

            Result.success(
                PairedSession(
                    uid = uid,
                    email = email,
                    displayName = name,
                    pairingHash = hash,
                    hashDigest = sha256Hex(hash),
                    refreshToken = rt,
                    apiKey = apiKey,
                    projectId = projectId,
                    siteUrl = siteUrl,
                )
            )
        } catch (_: Exception) {
            Result.failure(IllegalArgumentException("Could not read QR pairing payload."))
        }
    }

    private fun decodeToJsonString(input: String): String? {
        if (input.startsWith("{")) return input
        if (input.startsWith("st1hr_pair_")) {
            val b64 = input.removePrefix("st1hr_pair_").trim()
            return decodeBase64Url(b64)
        }
        if (input.startsWith("seen1hr://")) {
            val uri = Uri.parse(input)
            val dataParam = uri.getQueryParameter("d")?.trim().orEmpty()
            if (dataParam.startsWith("{")) return dataParam
            if (dataParam.isNotEmpty()) return decodeBase64Url(dataParam)
        }
        return null
    }

    private fun decodeBase64Url(b64: String): String? {
        return try {
            val normalized = b64.replace('-', '+').replace('_', '/')
            val padLen = (4 - normalized.length % 4) % 4
            val padded = normalized + "=".repeat(padLen)
            val bytes = Base64.decode(padded, Base64.DEFAULT)
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getValidIdToken(session: PairedSession, forceRefresh: Boolean = false): Result<String> {
        val nowMs = System.currentTimeMillis()
        val cached = prefs.getString("cachedIdToken", null)
        val expiryMs = prefs.getLong("idTokenExpiryMs", 0L)
        if (!forceRefresh && !cached.isNullOrBlank() && expiryMs > nowMs + 90_000L) {
            return Result.success(cached)
        }

        return withContext(Dispatchers.IO) {
            try {
                val formBody = FormBody.Builder()
                    .add("grant_type", "refresh_token")
                    .add("refresh_token", session.refreshToken)
                    .build()

                val req = Request.Builder()
                    .url("https://securetoken.googleapis.com/v1/token?key=${session.apiKey}")
                    .post(formBody)
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val errMsg = try {
                            JSONObject(rawBody).optJSONObject("error")?.optString("message") ?: "Auth HTTP ${resp.code}"
                        } catch (_: Exception) {
                            "Auth HTTP ${resp.code}"
                        }
                        return@withContext Result.failure(IllegalStateException(errMsg))
                    }

                    val json = JSONObject(rawBody)
                    val idToken = json.optString("id_token")
                    val returnedUid = json.optString("user_id")
                    val expiresSec = json.optString("expires_in", "3600").toLongOrNull() ?: 3600L
                    val newRefresh = json.optString("refresh_token", session.refreshToken)

                    if (idToken.isBlank()) {
                        return@withContext Result.failure(IllegalStateException("Missing id_token from Firebase."))
                    }
                    if (returnedUid.isNotBlank() && returnedUid != session.uid) {
                        return@withContext Result.failure(IllegalStateException("Account mismatch during token refresh."))
                    }

                    prefs.edit()
                        .putString("cachedIdToken", idToken)
                        .putLong("idTokenExpiryMs", nowMs + expiresSec * 1000L)
                        .putString("refreshToken", newRefresh.ifBlank { session.refreshToken })
                        .apply()

                    Result.success(idToken)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun verifyRemoteHash(session: PairedSession, idToken: String): HashVerifyResult {
        return withContext(Dispatchers.IO) {
            try {
                val url =
                    "https://firestore.googleapis.com/v1/projects/${session.projectId}/databases/(default)/documents/users/${session.uid}/settings/sep1hr"
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $idToken")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 404) {
                        return@withContext HashVerifyResult.Revoked(
                            "No active hash found on desktop. Create a new hash value on Sep 1 hr."
                        )
                    }
                    if (resp.code == 401 || resp.code == 403) {
                        return@withContext HashVerifyResult.Revoked(
                            "Firebase session expired or unauthorized. Rescan QR from Sep 1 hr."
                        )
                    }
                    if (!resp.isSuccessful) {
                        return@withContext HashVerifyResult.TransientError("Server status ${resp.code}")
                    }

                    val body = resp.body?.string().orEmpty()
                    val decoded = FirestoreCodec.decodeDocumentFields(JSONObject(body))
                    val isActive = decoded.optBoolean("active", false)
                    val remoteDigest = decoded.optString("activeHashDigest", "").trim()

                    if (!isActive || remoteDigest.isBlank()) {
                        return@withContext HashVerifyResult.Revoked(
                            "Mobile access was revoked on desktop."
                        )
                    }
                    if (!remoteDigest.equals(session.hashDigest, ignoreCase = true)) {
                        return@withContext HashVerifyResult.Revoked(
                            "A newer hash was created on desktop. Scan the new QR to continue."
                        )
                    }

                    sendSyncHeartbeat(url, idToken)
                    HashVerifyResult.Valid
                }
            } catch (e: Exception) {
                HashVerifyResult.TransientError(e.message ?: "Offline")
            }
        }
    }

    private fun sendSyncHeartbeat(docUrl: String, idToken: String) {
        try {
            val deviceLabel = buildString {
                val manu = Build.MANUFACTURER.orEmpty().trim()
                val model = Build.MODEL.orEmpty().trim()
                if (manu.isNotEmpty() && !model.startsWith(manu, ignoreCase = true)) {
                    append(manu.replaceFirstChar { it.uppercase() }).append(' ')
                }
                append(model.ifEmpty { "Android Phone" })
            }
            val bodyJson = FirestoreCodec.encodeDocument(
                mapOf(
                    "lastSyncedAt" to Instant.now().toString(),
                    "deviceName" to deviceLabel,
                )
            )
            val patchUrl = "$docUrl?updateMask.fieldPaths=lastSyncedAt&updateMask.fieldPaths=deviceName"
            val req = Request.Builder()
                .url(patchUrl)
                .header("Authorization", "Bearer $idToken")
                .patch(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().close()
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val PREFS_NAME = "seen_1hr_prefs"

        fun sha256Hex(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
