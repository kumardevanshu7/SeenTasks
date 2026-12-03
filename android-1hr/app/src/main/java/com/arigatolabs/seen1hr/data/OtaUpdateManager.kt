package com.arigatolabs.seen1hr.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.arigatolabs.seen1hr.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class OtaCheckOutcome(
    val updateAvailable: OtaReleaseInfo?,
    val fetchedVersionCode: Int,
    val fetchedVersionName: String,
    val sourceLabel: String,
    val checkedAt: String,
)

sealed interface OtaUiState {
    data object Hidden : OtaUiState
    data object Checking : OtaUiState
    data class UpToDate(
        val currentVersion: String,
        val fetchedCode: Int,
        val fetchedName: String,
        val sourceLabel: String,
        val checkedAt: String,
    ) : OtaUiState
    data class UpdateAvailable(val info: OtaReleaseInfo, val sourceLabel: String = "GitHub") : OtaUiState
    data class Downloading(
        val info: OtaReleaseInfo,
        val progressPct: Int,
        val downloadedMb: Float,
        val totalMb: Float,
    ) : OtaUiState
    data class NeedsInstallPermission(val info: OtaReleaseInfo, val apkFile: File) : OtaUiState
    data class ReadyRestartOrInstall(val info: OtaReleaseInfo, val apkFile: File) : OtaUiState
    data class JustUpdated(val versionName: String) : OtaUiState
    data class Error(val message: String, val retryInfo: OtaReleaseInfo? = null) : OtaUiState
}

class OtaUpdateManager(private val httpClient: OkHttpClient) {

    private data class ManifestEndpoint(
        val label: String,
        val url: String,
        val acceptHeader: String? = null,
    )

    suspend fun checkForUpdate(): Result<OtaCheckOutcome> {
        return withContext(Dispatchers.IO) {
            val cb = System.currentTimeMillis()
            val endpoints = listOf(
                ManifestEndpoint(
                    label = "GitHub API",
                    url = "$GITHUB_API_MANIFEST?ref=main&cb=$cb",
                    acceptHeader = "application/vnd.github.raw+json",
                ),
                ManifestEndpoint(
                    label = "Vercel Live",
                    url = "$VERCEL_MANIFEST?cb=$cb",
                ),
                ManifestEndpoint(
                    label = "GitHub Raw",
                    url = "$GITHUB_RAW_MANIFEST?cb=$cb",
                ),
                ManifestEndpoint(
                    label = "jsDelivr",
                    url = "$JSDELIVR_MANIFEST?cb=$cb",
                ),
            )

            var bestInfo: OtaReleaseInfo? = null
            var bestSource = ""
            var lastErr: Exception? = null

            for (ep in endpoints) {
                try {
                    val reqBuilder = Request.Builder()
                        .url(ep.url)
                        .header("Cache-Control", "no-cache, no-store, max-age=0")
                        .header("Pragma", "no-cache")
                        .header("User-Agent", "Seen1hr-OTA/${BuildConfig.VERSION_NAME}")
                        .get()
                    if (ep.acceptHeader != null) {
                        reqBuilder.header("Accept", ep.acceptHeader)
                    }

                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            lastErr = IllegalStateException("${ep.label} HTTP ${resp.code}")
                            return@use
                        }
                        val body = resp.body?.string().orEmpty().trim()
                        if (!body.startsWith("{")) {
                            lastErr = IllegalStateException("${ep.label} invalid JSON")
                            return@use
                        }
                        val json = JSONObject(body)
                        val remoteCode = json.optInt("versionCode", 0)
                        val remoteName = json.optString("versionName", "").trim()
                        val apkUrl = json.optString("apkUrl", VERCEL_APK).trim()
                            .ifBlank { VERCEL_APK }
                        val notes = json.optString("notes", "New update available.").trim()
                        val updatedAt = json.optString("updatedAt", "").trim()
                        val missedReleases = parseMissedReleases(
                            json = json,
                            remoteCode = remoteCode,
                            remoteName = remoteName,
                            fallbackNotes = notes,
                            remoteUpdatedAt = updatedAt,
                            installedCode = BuildConfig.VERSION_CODE,
                        )

                        if (remoteCode > 0 && remoteName.isNotEmpty()) {
                            if (bestInfo == null || remoteCode > bestInfo!!.versionCode) {
                                bestInfo = OtaReleaseInfo(
                                    versionCode = remoteCode,
                                    versionName = remoteName,
                                    apkUrl = apkUrl,
                                    notes = notes,
                                    updatedAt = updatedAt,
                                    missedReleases = missedReleases,
                                )
                                bestSource = ep.label
                            }
                        }
                    }
                } catch (e: Exception) {
                    lastErr = e
                }
                // Stop early as soon as a newer update is discovered
                if (bestInfo != null && bestInfo!!.versionCode > BuildConfig.VERSION_CODE) {
                    break
                }
            }

            val resolved = bestInfo
                ?: return@withContext Result.failure(
                    lastErr ?: IllegalStateException("Could not reach update servers.")
                )

            val checkedAt = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm:ss a"))
            val available = if (resolved.versionCode > BuildConfig.VERSION_CODE) resolved else null

            Result.success(
                OtaCheckOutcome(
                    updateAvailable = available,
                    fetchedVersionCode = resolved.versionCode,
                    fetchedVersionName = resolved.versionName,
                    sourceLabel = bestSource,
                    checkedAt = checkedAt,
                )
            )
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        info: OtaReleaseInfo,
        onProgress: (pct: Int, downloadedMb: Float, totalMb: Float) -> Unit,
    ): Result<File> {
        return withContext(Dispatchers.IO) {
            val otaDir = File(context.cacheDir, "ota")
            if (otaDir.exists()) otaDir.deleteRecursively()
            otaDir.mkdirs()

            val targetFile = File(otaDir, "seen-1hr-update.apk")
            val cb = System.currentTimeMillis()
            val urls = listOf(VERCEL_APK, info.apkUrl, GITHUB_RAW_APK, JSDELIVR_APK)
                .map { u -> if (u.contains('?')) "$u&cb=$cb" else "$u?cb=$cb" }
                .distinct()

            var lastErr: Exception? = null
            for (downloadUrl in urls) {
                try {
                    val req = Request.Builder()
                        .url(downloadUrl)
                        .header("Cache-Control", "no-cache, no-store")
                        .header("Pragma", "no-cache")
                        .get()
                        .build()

                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            lastErr = IllegalStateException("Download HTTP ${resp.code}")
                            return@use
                        }
                        val body = resp.body ?: run {
                            lastErr = IllegalStateException("Empty APK response")
                            return@use
                        }
                        val ctype = (resp.header("Content-Type") ?: "").lowercase()
                        if (ctype.contains("text/html")) {
                            lastErr = IllegalStateException("Unexpected HTML response")
                            return@use
                        }

                        val totalBytes = body.contentLength()
                        var downloaded = 0L
                        body.byteStream().use { input ->
                            FileOutputStream(targetFile).use { output ->
                                val buf = ByteArray(16 * 1024)
                                var lastReportedPct = -1
                                while (true) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    output.write(buf, 0, read)
                                    downloaded += read
                                    val pct = if (totalBytes > 0L) {
                                        ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    } else {
                                        0
                                    }
                                    if (pct != lastReportedPct || downloaded == totalBytes) {
                                        lastReportedPct = pct
                                        onProgress(
                                            pct,
                                            downloaded / (1024f * 1024f),
                                            if (totalBytes > 0L) totalBytes / (1024f * 1024f) else 0f,
                                        )
                                    }
                                }
                            }
                        }

                        if (!targetFile.exists() || targetFile.length() < 1_000_000L) {
                            lastErr = IllegalStateException("Downloaded APK appears incomplete.")
                            return@use
                        }

                        // Guard against stale CDN-cached APK binary returning an older versionCode
                        val archiveVersionCode = readApkVersionCode(context, targetFile)
                        if (archiveVersionCode != null && archiveVersionCode < info.versionCode.toLong()) {
                            lastErr = IllegalStateException(
                                "Mirror served stale build $archiveVersionCode (< ${info.versionCode}), trying next mirror"
                            )
                            return@use
                        }

                        return@withContext Result.success(targetFile)
                    }
                } catch (e: Exception) {
                    lastErr = e
                }
            }
            Result.failure(lastErr ?: IllegalStateException("APK download failed."))
        }
    }

    private fun parseMissedReleases(
        json: JSONObject,
        remoteCode: Int,
        remoteName: String,
        fallbackNotes: String,
        remoteUpdatedAt: String,
        installedCode: Int,
    ): List<OtaReleaseEntry> {
        val rawArr: JSONArray? = json.optJSONArray("releases")
        val collected = mutableListOf<OtaReleaseEntry>()
        if (rawArr != null) {
            for (i in 0 until rawArr.length()) {
                val obj = rawArr.optJSONObject(i) ?: continue
                val code = obj.optInt("versionCode", 0)
                val name = obj.optString("versionName", "").trim()
                if (code <= installedCode || code > remoteCode || name.isEmpty()) continue
                val points = mutableListOf<String>()
                val ptsArr = obj.optJSONArray("points")
                if (ptsArr != null) {
                    for (j in 0 until ptsArr.length()) {
                        val pt = ptsArr.optString(j, "").trim()
                        if (pt.isNotEmpty()) points.add(pt)
                    }
                }
                if (points.isEmpty()) {
                    val itemNotes = obj.optString("notes", "").trim()
                    if (itemNotes.isNotEmpty()) points.addAll(splitNotesToPoints(itemNotes))
                }
                if (points.isNotEmpty()) {
                    collected.add(
                        OtaReleaseEntry(
                            versionCode = code,
                            versionName = name,
                            points = points,
                            updatedAt = obj.optString("updatedAt", "").trim(),
                        )
                    )
                }
            }
        }
        val sorted = collected
            .distinctBy { it.versionCode }
            .sortedByDescending { it.versionCode }
            .toMutableList()
        if (sorted.none { it.versionCode == remoteCode } && fallbackNotes.isNotBlank()) {
            sorted.add(
                0,
                OtaReleaseEntry(
                    versionCode = remoteCode,
                    versionName = remoteName,
                    points = splitNotesToPoints(fallbackNotes),
                    updatedAt = remoteUpdatedAt,
                )
            )
        }
        return sorted
    }

    private fun splitNotesToPoints(notes: String): List<String> {
        val byLines = notes.split('\n', ';')
            .map { it.trim().trimStart('•', '-', '*').trim() }
            .filter { it.isNotEmpty() }
        return if (byLines.isNotEmpty()) byLines else listOf(notes.trim())
    }

    private fun readApkVersionCode(context: Context, apkFile: File): Long? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            } ?: return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun restartApp(activity: Activity) {
        val launchIntent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
            ?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        if (launchIntent != null) {
            activity.startActivity(launchIntent)
        }
        activity.finishAffinity()
        Runtime.getRuntime().exit(0)
    }

    companion object {
        const val GITHUB_API_MANIFEST =
            "https://api.github.com/repos/kumardevanshu7/SeenTasks/contents/public/apk/version.json"
        const val VERCEL_MANIFEST =
            "https://seen-tasks.vercel.app/apk/version.json"
        const val GITHUB_RAW_MANIFEST =
            "https://raw.githubusercontent.com/kumardevanshu7/SeenTasks/main/public/apk/version.json"
        const val JSDELIVR_MANIFEST =
            "https://cdn.jsdelivr.net/gh/kumardevanshu7/SeenTasks@main/public/apk/version.json"

        const val VERCEL_APK =
            "https://seen-tasks.vercel.app/apk/seen-1hr.apk"
        const val GITHUB_RAW_APK =
            "https://raw.githubusercontent.com/kumardevanshu7/SeenTasks/main/public/apk/seen-1hr.apk"
        const val JSDELIVR_APK =
            "https://cdn.jsdelivr.net/gh/kumardevanshu7/SeenTasks@main/public/apk/seen-1hr.apk"
    }
}
