package com.arigatolabs.seen1hr.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.arigatolabs.seen1hr.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

sealed interface OtaUiState {
    data object Hidden : OtaUiState
    data object Checking : OtaUiState
    data class UpToDate(val currentVersion: String) : OtaUiState
    data class UpdateAvailable(val info: OtaReleaseInfo) : OtaUiState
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

    suspend fun checkForUpdate(): Result<OtaReleaseInfo?> {
        return withContext(Dispatchers.IO) {
            val cb = System.currentTimeMillis()
            val candidates = listOf(
                "$GITHUB_RAW_MANIFEST?cb=$cb",
                "$JSDELIVR_MANIFEST?cb=$cb",
            )
            var lastErr: Exception? = null
            for (url in candidates) {
                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("Cache-Control", "no-cache")
                        .get()
                        .build()

                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            lastErr = IllegalStateException("Manifest HTTP ${resp.code}")
                            return@use
                        }
                        val body = resp.body?.string().orEmpty().trim()
                        if (!body.startsWith("{")) {
                            lastErr = IllegalStateException("Invalid manifest format")
                            return@use
                        }
                        val json = JSONObject(body)
                        val remoteCode = json.optInt("versionCode", 0)
                        val remoteName = json.optString("versionName", "").trim()
                        val apkUrl = json.optString("apkUrl", GITHUB_RAW_APK).trim()
                            .ifBlank { GITHUB_RAW_APK }
                        val notes = json.optString("notes", "New update ready from GitHub.").trim()
                        val updatedAt = json.optString("updatedAt", "").trim()

                        if (remoteCode > BuildConfig.VERSION_CODE && remoteName.isNotEmpty()) {
                            return@withContext Result.success(
                                OtaReleaseInfo(
                                    versionCode = remoteCode,
                                    versionName = remoteName,
                                    apkUrl = apkUrl,
                                    notes = notes,
                                    updatedAt = updatedAt,
                                )
                            )
                        }
                        return@withContext Result.success(null)
                    }
                } catch (e: Exception) {
                    lastErr = e
                }
            }
            Result.failure(lastErr ?: IllegalStateException("Could not check GitHub updates."))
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
            val urls = listOf(info.apkUrl, GITHUB_RAW_APK, JSDELIVR_APK)
                .map { u -> if (u.contains('?')) "$u&cb=$cb" else "$u?cb=$cb" }
                .distinct()

            var lastErr: Exception? = null
            for (downloadUrl in urls) {
                try {
                    val req = Request.Builder()
                        .url(downloadUrl)
                        .header("Cache-Control", "no-cache")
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

                        // Basic sanity check: valid Android APK ZIP begins with PK\x03\x04 and > 1 MB
                        if (!targetFile.exists() || targetFile.length() < 1_000_000L) {
                            lastErr = IllegalStateException("Downloaded APK appears incomplete.")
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
        const val GITHUB_RAW_MANIFEST =
            "https://raw.githubusercontent.com/kumardevanshu7/SeenTasks/main/public/apk/version.json"
        const val JSDELIVR_MANIFEST =
            "https://cdn.jsdelivr.net/gh/kumardevanshu7/SeenTasks@main/public/apk/version.json"
        const val GITHUB_RAW_APK =
            "https://raw.githubusercontent.com/kumardevanshu7/SeenTasks/main/public/apk/seen-1hr.apk"
        const val JSDELIVR_APK =
            "https://cdn.jsdelivr.net/gh/kumardevanshu7/SeenTasks@main/public/apk/seen-1hr.apk"
    }
}
