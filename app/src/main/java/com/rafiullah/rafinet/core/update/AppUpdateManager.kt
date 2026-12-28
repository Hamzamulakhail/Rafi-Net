package com.rafiullah.rafinet.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.rafiullah.rafinet.BuildConfig
import com.rafiullah.rafinet.core.model.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val assetName: String
)

sealed class UpdateState {
    object Idle : UpdateState()
    object Checking : UpdateState()
    data class UpToDate(val currentVersion: String) : UpdateState()
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateState()
    data class Downloading(
        val release: ReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : UpdateState()
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

/**
 * Pure JVM-testable version comparator for GitHub release tags (e.g. "v1.0.5", "1.2", "v1.0-build.12").
 */
object UpdateVersionHelper {
    fun normalizeVersion(tag: String): String {
        return tag.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .trim()
    }

    /**
     * Returns true if [remoteTag] represents a newer version than [currentVersion].
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = normalizeVersion(remoteTag).split('.').mapNotNull { it.toIntOrNull() }
        val localParts = normalizeVersion(currentVersion).split('.').mapNotNull { it.toIntOrNull() }
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    fun parseLatestReleaseJson(jsonBody: String): ReleaseInfo? {
        val obj = JSONObject(jsonBody)
        val tagName = obj.optString("tag_name", "").trim()
        if (tagName.isEmpty()) return null
        val notes = obj.optString("body", "").trim()
        val assets = obj.optJSONArray("assets") ?: return null
        var bestUrl = ""
        var bestSize = 0L
        var bestName = ""
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            if (name.endsWith(".apk", ignoreCase = true)) {
                bestUrl = asset.optString("browser_download_url", "")
                bestSize = asset.optLong("size", 0L)
                bestName = name
                break
            }
        }
        if (bestUrl.isBlank()) return null
        return ReleaseInfo(
            tagName = tagName,
            versionName = normalizeVersion(tagName),
            releaseNotes = notes,
            apkDownloadUrl = bestUrl,
            apkSizeBytes = bestSize,
            assetName = bestName
        )
    }

    fun formatMb(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

/**
 * Checks GitHub Releases for newer APK builds, downloads with live progress,
 * and launches Android package installer via FileProvider.
 */
class AppUpdateManager(private val context: Context) {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun resetState() {
        _state.value = UpdateState.Idle
    }

    suspend fun checkForUpdates(githubRepo: String): UpdateState = withContext(Dispatchers.IO) {
        val cleanRepo = githubRepo.trim()
            .removePrefix("https://github.com/")
            .removeSuffix(".git")
            .trim('/')
        val currentVer = BuildConfig.VERSION_NAME
        if (!cleanRepo.contains('/')) {
            val err = UpdateState.Error("Update service is not available right now")
            _state.value = err
            return@withContext err
        }

        _state.value = UpdateState.Checking
        try {
            val apiUrl = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RafiNet-Android/$currentVer")
                .build()

            val release = client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    AppLogger.i(TAG, "No newer release published yet (HTTP 404); treating as latest version")
                    return@use null
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Unable to check for updates right now")
                }
                val body = resp.body?.string().orEmpty()
                UpdateVersionHelper.parseLatestReleaseJson(body)
            }

            val result = if (release != null && UpdateVersionHelper.isNewerVersion(release.tagName, currentVer)) {
                AppLogger.i(TAG, "New version available: ${release.tagName} (current: $currentVer)")
                UpdateState.UpdateAvailable(release)
            } else {
                AppLogger.i(TAG, "App is on the latest version ($currentVer)")
                UpdateState.UpToDate(currentVer)
            }
            _state.value = result
            result
        } catch (e: Exception) {
            AppLogger.w(TAG, "Update check failed: ${e.message}")
            val friendly = when (e) {
                is java.net.UnknownHostException,
                is java.net.SocketTimeoutException,
                is java.net.ConnectException -> "No internet connection — please try again"
                else -> "Unable to check for updates right now"
            }
            val err = UpdateState.Error(friendly)
            _state.value = err
            err
        }
    }

    suspend fun downloadAndPrepareInstall(release: ReleaseInfo): UpdateState = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "rafinet-update.apk")
            if (apkFile.exists()) apkFile.delete()

            _state.value = UpdateState.Downloading(release, 0L, release.apkSizeBytes, 0)

            val req = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "RafiNet-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IllegalStateException("Empty download body")
                val totalBytes = if (body.contentLength() > 0L) body.contentLength() else release.apkSizeBytes
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                var lastEmitTime = 0L

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 120L || downloaded == totalBytes) {
                                lastEmitTime = now
                                val pct = if (totalBytes > 0L) {
                                    ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else 0
                                _state.value = UpdateState.Downloading(release, downloaded, totalBytes, pct)
                            }
                        }
                        output.flush()
                    }
                }
            }

            val ready = UpdateState.ReadyToInstall(release, apkFile)
            _state.value = ready
            ready
        } catch (e: Exception) {
            AppLogger.e(TAG, "APK download failed: ${e.message}", e)
            val err = UpdateState.Error(e.message ?: "Download failed")
            _state.value = err
            err
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun openInstallUnknownAppsSettings(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "com.rafiullah.rafinet.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed launching APK installer: ${e.message}", e)
            _state.value = UpdateState.Error("Unable to open installer: ${e.message}")
            false
        }
    }

    companion object {
        private const val TAG = "AppUpdateManager"
    }
}
