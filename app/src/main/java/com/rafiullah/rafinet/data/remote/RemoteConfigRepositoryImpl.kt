package com.rafiullah.rafinet.data.remote

import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.security.QrCodeHelper
import com.rafiullah.rafinet.data.repository.ServerProfileRepository
import com.rafiullah.rafinet.data.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class RemoteAppConfig(
    val announcement: String = "",
    val minVersionCode: Int = 0,
    val forceUpdate: Boolean = false,
    val serversUrl: String = ""
)

data class ParsedRemoteServers(
    val version: Int,
    val profiles: List<ServerProfile>,
    val announcement: String = "",
    val minVersionCode: Int = 0
)

/**
 * Pure JVM-testable parser for GitHub-hosted official server feeds.
 * Supports:
 *  - Plain JSON object: `{ "version": 1, "announcement": "...", "servers": [...] }`
 *  - Plain JSON array: `[ { ... }, ... ]`
 *  - Optional AES-256-GCM envelope prepared for Phase 2 Admin App: `enc_v1:<base64(iv12 + cipher+tag)>`
 */
object RemoteFeedParser {
    private const val ENC_PREFIX = "enc_v1:"

    fun parseServersFeed(rawBody: String, decryptionKeyUtf8: String? = null): ParsedRemoteServers {
        val trimmed = rawBody.trim()
        require(trimmed.isNotEmpty()) { "Empty remote server feed" }

        val jsonText = if (trimmed.startsWith(ENC_PREFIX)) {
            require(!decryptionKeyUtf8.isNullOrBlank()) { "Encrypted feed requires decryption key" }
            decryptAesGcmEnvelope(trimmed.removePrefix(ENC_PREFIX), decryptionKeyUtf8)
        } else {
            trimmed
        }

        return if (jsonText.trimStart().startsWith("[")) {
            val arr = JSONArray(jsonText)
            ParsedRemoteServers(
                version = 1,
                profiles = parseServerArray(arr)
            )
        } else {
            val obj = JSONObject(jsonText)
            val arr = obj.optJSONArray("servers") ?: JSONArray()
            ParsedRemoteServers(
                version = obj.optInt("version", 1),
                profiles = parseServerArray(arr),
                announcement = obj.optString("announcement", ""),
                minVersionCode = obj.optInt("minVersionCode", 0)
            )
        }
    }

    fun parseAppConfig(rawBody: String): RemoteAppConfig {
        val obj = JSONObject(rawBody.trim())
        return RemoteAppConfig(
            announcement = obj.optString("announcement", ""),
            minVersionCode = obj.optInt("minVersionCode", 0),
            forceUpdate = obj.optBoolean("forceUpdate", false),
            serversUrl = obj.optString("serversUrl", "")
        )
    }

    private fun parseServerArray(arr: JSONArray): List<ServerProfile> {
        val list = mutableListOf<ServerProfile>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val host = item.optString("host", "").trim()
            if (host.isEmpty()) continue
            val profile = QrCodeHelper.parseProfileFromJsonObject(item, isOfficial = true)
            // Ensure official IDs stay stable and never collide with personal user IDs
            val stableId = if (profile.id.startsWith("official_")) profile.id else "official_${profile.id}"
            list.add(profile.copy(id = stableId, isOfficial = true))
        }
        return list
    }

    private fun decryptAesGcmEnvelope(b64Payload: String, keyUtf8: String): String {
        val combined = Base64.getDecoder().decode(b64Payload.trim())
        require(combined.size > 12 + 16) { "Invalid encrypted payload size" }
        val iv = combined.copyOfRange(0, 12)
        val ciphertext = combined.copyOfRange(12, combined.size)
        val keyBytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(keyUtf8.toByteArray(Charsets.UTF_8))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    fun buildRawServersUrl(repo: String, branch: String = "main"): String? {
        val cleanRepo = repo.trim()
            .removePrefix("https://github.com/")
            .removeSuffix(".git")
            .trim('/')
        if (!cleanRepo.contains('/')) return null
        val cleanBranch = branch.trim().ifBlank { "main" }
        return "https://raw.githubusercontent.com/$cleanRepo/$cleanBranch/remote/servers.json"
    }

    fun buildRawAppConfigUrl(repo: String, branch: String = "main"): String? {
        val cleanRepo = repo.trim()
            .removePrefix("https://github.com/")
            .removeSuffix(".git")
            .trim('/')
        if (!cleanRepo.contains('/')) return null
        val cleanBranch = branch.trim().ifBlank { "main" }
        return "https://raw.githubusercontent.com/$cleanRepo/$cleanBranch/remote/app_config.json"
    }
}

class RemoteConfigRepositoryImpl(
    private val profileRepository: ServerProfileRepository,
    private val settingsRepository: SettingsRepository? = null
) : RemoteConfigRepository {

    private val _configState = MutableStateFlow<RemoteConfigResult>(RemoteConfigResult.Idle)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    override fun fetchRemoteProfilesFlow(): Flow<RemoteConfigResult> = _configState.asStateFlow()

    override suspend fun syncProfilesFromRemote(endpointUrl: String?): RemoteConfigResult = withContext(Dispatchers.IO) {
        val settings = settingsRepository?.getSettings()
        val repo = settings?.githubRepo?.takeIf { it.isNotBlank() }
            ?: com.rafiullah.rafinet.BuildConfig.GITHUB_REPO
        val branch = settings?.githubBranch?.takeIf { it.isNotBlank() } ?: "main"
        val resolvedUrl = endpointUrl?.takeIf { it.isNotBlank() }
            ?: RemoteFeedParser.buildRawServersUrl(repo, branch)

        if (resolvedUrl.isNullOrBlank()) {
            AppLogger.d(TAG, "Official server sync skipped: GitHub repository not configured")
            val idle = RemoteConfigResult.Idle
            _configState.value = idle
            return@withContext idle
        }

        if (!resolvedUrl.startsWith("https://", ignoreCase = true)) {
            val err = RemoteConfigResult.Error("Sync URL must use HTTPS")
            _configState.value = err
            return@withContext err
        }

        _configState.value = RemoteConfigResult.Loading
        try {
            AppLogger.i(TAG, "Auto-syncing official servers from $resolvedUrl")
            val cacheBuster = if (resolvedUrl.contains('?')) "&t=${System.currentTimeMillis()}" else "?t=${System.currentTimeMillis()}"
            val request = Request.Builder()
                .url(resolvedUrl + cacheBuster)
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "RafiNet-Android")
                .build()

            val parsed = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                RemoteFeedParser.parseServersFeed(body)
            }

            // Optional companion app_config.json (ignore 404 gracefully)
            var announcement = parsed.announcement
            var minVersionCode = parsed.minVersionCode
            val configUrl = RemoteFeedParser.buildRawAppConfigUrl(repo, branch)
            if (!configUrl.isNullOrBlank()) {
                runCatching {
                    val cfgReq = Request.Builder()
                        .url("$configUrl?t=${System.currentTimeMillis()}")
                        .header("Cache-Control", "no-cache")
                        .header("User-Agent", "RafiNet-Android")
                        .build()
                    httpClient.newCall(cfgReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val cfgBody = resp.body?.string().orEmpty()
                            val cfg = RemoteFeedParser.parseAppConfig(cfgBody)
                            if (cfg.announcement.isNotBlank()) announcement = cfg.announcement
                            if (cfg.minVersionCode > 0) minVersionCode = cfg.minVersionCode
                        }
                    }
                }
            }

            // Replace ONLY official synced profiles; personal user servers stay untouched!
            profileRepository.replaceOfficialProfiles(parsed.profiles)
            settingsRepository?.updateRemoteSyncMeta(
                timestampMs = System.currentTimeMillis(),
                announcement = announcement,
                minVersionCode = minVersionCode
            )

            AppLogger.i(TAG, "Synced ${parsed.profiles.size} official server(s) from GitHub")
            val success = RemoteConfigResult.Success(parsed.profiles, isVerified = true)
            _configState.value = success
            success
        } catch (e: Exception) {
            AppLogger.w(TAG, "Official server sync failed: ${e.message}")
            val err = RemoteConfigResult.Error(e.message ?: "Failed to sync official servers")
            _configState.value = err
            err
        }
    }

    companion object {
        private const val TAG = "RemoteConfig"
    }
}
