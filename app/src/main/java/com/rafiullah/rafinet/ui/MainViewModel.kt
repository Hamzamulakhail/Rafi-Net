package com.rafiullah.rafinet.ui

import android.app.Application
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rafiullah.rafinet.RafiNetApp
import com.rafiullah.rafinet.core.database.SpeedTestResultEntity
import com.rafiullah.rafinet.core.location.GeoIpHelper
import com.rafiullah.rafinet.core.location.MockLocationManager
import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.InstalledApp
import com.rafiullah.rafinet.core.model.LogEntry
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.SplitTunnelMode
import com.rafiullah.rafinet.core.model.ThemeMode
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.model.TunnelSettings
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.core.model.VpnStatus
import com.rafiullah.rafinet.core.tunnel.LeakTestHelper
import com.rafiullah.rafinet.core.tunnel.LeakTestResult
import com.rafiullah.rafinet.core.tunnel.PingHelper
import com.rafiullah.rafinet.core.update.ReleaseInfo
import com.rafiullah.rafinet.core.update.UpdateState
import com.rafiullah.rafinet.core.vpn.RafiNetVpnService
import com.rafiullah.rafinet.data.remote.RemoteConfigResult
import com.rafiullah.rafinet.data.repository.ServerProfileRepository
import com.rafiullah.rafinet.data.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen {
    HOME,
    SERVERS,
    SPEED_TEST,
    LEAK_TEST,
    SETTINGS,
    SPLIT_TUNNEL,
    LOGS,
    SERVER_EDITOR
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RafiNetApp
    private val profileRepository: ServerProfileRepository = app.profileRepository
    private val settingsRepository: SettingsRepository = app.settingsRepository
    private val remoteConfigRepository = app.remoteConfigRepository
    val appUpdateManager = app.appUpdateManager

    val mockLocationManager = MockLocationManager(application)

    val vpnStatus: StateFlow<VpnStatus> = RafiNetVpnService.vpnStatusFlow
    val liveLogs: StateFlow<List<LogEntry>> = AppLogger.logFlow
    val remoteSyncState: StateFlow<RemoteConfigResult> = remoteConfigRepository.fetchRemoteProfilesFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, RemoteConfigResult.Idle)
    val updateState: StateFlow<UpdateState> = appUpdateManager.state

    val profiles: StateFlow<List<ServerProfile>> = profileRepository.getProfilesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<TunnelSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TunnelSettings())

    val onboardingDone: StateFlow<Boolean?> = settingsRepository.onboardingDoneFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val selectedServerId: StateFlow<String> = settingsRepository.selectedServerIdFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "auto")

    val speedTestHistory: StateFlow<List<SpeedTestResultEntity>> = app.database.speedTestDao().getRecentSpeedTestsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeProfile = MutableStateFlow<ServerProfile?>(null)
    val activeProfile: StateFlow<ServerProfile?> = _activeProfile.asStateFlow()

    private val _editingProfileId = MutableStateFlow<String?>(null)
    val editingProfileId: StateFlow<String?> = _editingProfileId.asStateFlow()

    private val _editorFormState = MutableStateFlow(com.rafiullah.rafinet.core.model.ServerEditorFormState())
    val editorFormState: StateFlow<com.rafiullah.rafinet.core.model.ServerEditorFormState> = _editorFormState.asStateFlow()

    val mockLocationStatus: StateFlow<com.rafiullah.rafinet.core.location.MockLocationStatus> = mockLocationManager.status
    private val _locationCheckResult = MutableStateFlow<com.rafiullah.rafinet.core.location.LocationCheckResult?>(null)
    val locationCheckResult: StateFlow<com.rafiullah.rafinet.core.location.LocationCheckResult?> = _locationCheckResult.asStateFlow()
    private val _isCheckingLocation = MutableStateFlow(false)
    val isCheckingLocation: StateFlow<Boolean> = _isCheckingLocation.asStateFlow()

    private val _isSyncingMockLocation = MutableStateFlow(false)
    val isSyncingMockLocation: StateFlow<Boolean> = _isSyncingMockLocation.asStateFlow()

    private val _currentScreen = MutableStateFlow(Screen.HOME)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()
    private var fetchPublicIpJob: Job? = null
    private var syncMockJob: Job? = null

private data class Quad<out A, out B, out C, out D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

    fun openServerEditor(profileId: String?) {
        _editingProfileId.value = profileId
        val existing = if (profileId != null) profiles.value.firstOrNull { it.id == profileId } else null
        if (existing != null) {
            val (l1, sshT, proxyT, wgT) = when (existing.protocol) {
                TunnelProtocol.WIREGUARD -> Quad(
                    com.rafiullah.rafinet.core.model.Level1Protocol.WIREGUARD,
                    com.rafiullah.rafinet.core.model.SshType.SSH_SSL_STUNNEL,
                    com.rafiullah.rafinet.core.model.ProxyType.SOCKS5,
                    com.rafiullah.rafinet.core.model.WireGuardType.MANUAL
                )
                TunnelProtocol.SOCKS5 -> Quad(
                    com.rafiullah.rafinet.core.model.Level1Protocol.PROXY,
                    com.rafiullah.rafinet.core.model.SshType.SSH_SSL_STUNNEL,
                    com.rafiullah.rafinet.core.model.ProxyType.SOCKS5,
                    com.rafiullah.rafinet.core.model.WireGuardType.MANUAL
                )
                TunnelProtocol.SOCKS4 -> Quad(
                    com.rafiullah.rafinet.core.model.Level1Protocol.PROXY,
                    com.rafiullah.rafinet.core.model.SshType.SSH_SSL_STUNNEL,
                    com.rafiullah.rafinet.core.model.ProxyType.SOCKS4,
                    com.rafiullah.rafinet.core.model.WireGuardType.MANUAL
                )
                TunnelProtocol.HTTP_PROXY -> Quad(
                    com.rafiullah.rafinet.core.model.Level1Protocol.PROXY,
                    com.rafiullah.rafinet.core.model.SshType.SSH_SSL_STUNNEL,
                    if (existing.tlsEnabled) com.rafiullah.rafinet.core.model.ProxyType.HTTPS else if (existing.customPayload != null) com.rafiullah.rafinet.core.model.ProxyType.HTTP_CONNECT else com.rafiullah.rafinet.core.model.ProxyType.HTTP,
                    com.rafiullah.rafinet.core.model.WireGuardType.MANUAL
                )
                TunnelProtocol.V2RAY -> Quad(
                    com.rafiullah.rafinet.core.model.Level1Protocol.V2RAY,
                    com.rafiullah.rafinet.core.model.SshType.SSH_SSL_STUNNEL,
                    com.rafiullah.rafinet.core.model.ProxyType.SOCKS5,
                    com.rafiullah.rafinet.core.model.WireGuardType.MANUAL
                )
                else -> {
                    val sType = when {
                        existing.customPayload != null -> com.rafiullah.rafinet.core.model.SshType.SSH_HTTP_PAYLOAD
                        existing.sni.isNotBlank() -> com.rafiullah.rafinet.core.model.SshType.SSH_SNI
                        existing.port == 22 -> com.rafiullah.rafinet.core.model.SshType.DIRECT_SSH
                        else -> com.rafiullah.rafinet.core.model.SshType.SSH_SSL_STUNNEL
                    }
                    Quad(
                        com.rafiullah.rafinet.core.model.Level1Protocol.SSH,
                        sType,
                        com.rafiullah.rafinet.core.model.ProxyType.SOCKS5,
                        com.rafiullah.rafinet.core.model.WireGuardType.MANUAL
                    )
                }
            }

            _editorFormState.value = com.rafiullah.rafinet.core.model.ServerEditorFormState(
                editingId = existing.id,
                level1Protocol = l1,
                sshType = sshT,
                proxyType = proxyT,
                wireGuardType = wgT,
                name = existing.name,
                host = existing.host,
                port = existing.port.toString(),
                countryCode = existing.countryCode,
                sshUser = existing.sshUser,
                authType = existing.authType,
                password = existing.password ?: "",
                privateKey = existing.privateKey ?: "",
                sni = existing.sni,
                customPayload = existing.customPayload ?: com.rafiullah.rafinet.core.model.PayloadPreset.getTemplate(com.rafiullah.rafinet.core.model.PayloadPreset.STANDARD_GET),
                proxyUser = existing.proxyUsername ?: "",
                proxyPass = existing.proxyPassword ?: "",
                wgPrivateKey = existing.wgPrivateKey ?: "",
                wgPublicKey = existing.wgPublicKey ?: "",
                wgPeerEndpoint = existing.wgPeerEndpoint ?: "",
                wgInterfaceAddress = existing.wgInterfaceAddress ?: "10.0.0.2/32",
                wgInterfaceDns = existing.wgInterfaceDns ?: "1.1.1.1",
                v2RayType = runCatching { com.rafiullah.rafinet.core.model.V2RayType.valueOf(existing.v2rayType.uppercase()) }.getOrDefault(com.rafiullah.rafinet.core.model.V2RayType.VMESS),
                v2rayUuid = existing.v2rayUuid ?: "",
                v2rayAlterId = existing.v2rayAlterId.toString(),
                v2raySecurity = existing.v2raySecurity,
                v2rayNetwork = existing.v2rayNetwork,
                v2rayWsPath = existing.v2rayWsPath,
                v2rayHostHeader = existing.v2rayHostHeader,
                v2rayFingerprint = existing.v2rayFingerprint,
                v2rayPublicKey = existing.v2rayPublicKey,
                v2rayShortId = existing.v2rayShortId,
                v2rayFlow = existing.v2rayFlow,
                v2rayMethod = existing.v2rayMethod,
                v2rayTls = existing.v2rayTls,
                v2rayReality = existing.v2rayReality,
                isFavorite = existing.isFavorite
            )
        } else {
            _editorFormState.value = com.rafiullah.rafinet.core.model.ServerEditorFormState(
                editingId = null,
                level1Protocol = com.rafiullah.rafinet.core.model.Level1Protocol.SSH,
                sshType = com.rafiullah.rafinet.core.model.SshType.SSH_SSL_STUNNEL,
                port = "443"
            )
        }
        _currentScreen.value = Screen.SERVER_EDITOR
    }

    fun updateEditorForm(transform: (com.rafiullah.rafinet.core.model.ServerEditorFormState) -> com.rafiullah.rafinet.core.model.ServerEditorFormState) {
        _editorFormState.value = transform(_editorFormState.value)
    }

    fun setEditorLevel1Protocol(protocol: com.rafiullah.rafinet.core.model.Level1Protocol) {
        val current = _editorFormState.value
        val (newSshType, newProxyType, newWgType, defaultPort) = when (protocol) {
            com.rafiullah.rafinet.core.model.Level1Protocol.SSH -> Quad(
                com.rafiullah.rafinet.core.model.SshType.SSH_SSL_STUNNEL,
                current.proxyType,
                current.wireGuardType,
                "443"
            )
            com.rafiullah.rafinet.core.model.Level1Protocol.WIREGUARD -> Quad(
                current.sshType,
                current.proxyType,
                com.rafiullah.rafinet.core.model.WireGuardType.MANUAL,
                "51820"
            )
            com.rafiullah.rafinet.core.model.Level1Protocol.PROXY -> Quad(
                current.sshType,
                com.rafiullah.rafinet.core.model.ProxyType.SOCKS5,
                current.wireGuardType,
                "1080"
            )
            com.rafiullah.rafinet.core.model.Level1Protocol.V2RAY -> Quad(
                current.sshType,
                current.proxyType,
                current.wireGuardType,
                "443"
            )
        }

        _editorFormState.value = current.copy(
            level1Protocol = protocol,
            sshType = newSshType,
            proxyType = newProxyType,
            wireGuardType = newWgType,
            port = defaultPort
        )
    }

    fun setEditorSshType(type: com.rafiullah.rafinet.core.model.SshType) {
        _editorFormState.value = _editorFormState.value.copy(
            sshType = type,
            port = type.defaultPort.toString(),
            customPayload = if (type == com.rafiullah.rafinet.core.model.SshType.SSH_HTTP_PAYLOAD && _editorFormState.value.customPayload.isBlank()) {
                com.rafiullah.rafinet.core.model.PayloadPreset.getTemplate(_editorFormState.value.payloadPreset)
            } else _editorFormState.value.customPayload
        )
    }

    fun setEditorProxyType(type: com.rafiullah.rafinet.core.model.ProxyType) {
        _editorFormState.value = _editorFormState.value.copy(
            proxyType = type,
            port = type.defaultPort.toString()
        )
    }

    fun setEditorWireGuardType(type: com.rafiullah.rafinet.core.model.WireGuardType) {
        _editorFormState.value = _editorFormState.value.copy(wireGuardType = type)
    }

    fun setEditorPayloadPreset(preset: com.rafiullah.rafinet.core.model.PayloadPreset) {
        _editorFormState.value = _editorFormState.value.copy(
            payloadPreset = preset,
            customPayload = com.rafiullah.rafinet.core.model.PayloadPreset.getTemplate(preset)
        )
    }

    fun resetEditorPayloadTemplate() {
        val preset = _editorFormState.value.payloadPreset
        _editorFormState.value = _editorFormState.value.copy(
            customPayload = com.rafiullah.rafinet.core.model.PayloadPreset.getTemplate(preset)
        )
    }

    fun parseAndApplyWireGuardConf(conf: String): Boolean {
        val parsed = com.rafiullah.rafinet.core.tunnel.wireguard.WireGuardConfigHelper.fromConf(conf)
        return if (parsed != null) {
            _editorFormState.value = _editorFormState.value.copy(
                host = parsed.host,
                port = parsed.port.toString(),
                wgPrivateKey = parsed.wgPrivateKey ?: "",
                wgPublicKey = parsed.wgPublicKey ?: "",
                wgPeerEndpoint = parsed.wgPeerEndpoint ?: "",
                wgInterfaceAddress = parsed.wgInterfaceAddress ?: "10.0.0.2/32",
                wgInterfaceDns = parsed.wgInterfaceDns ?: "1.1.1.1",
                wireGuardConfText = conf
            )
            true
        } else false
    }

    fun saveEditorForm() {
        val s = _editorFormState.value
        val portNum = s.port.toIntOrNull() ?: 443

        val protocol = when (s.level1Protocol) {
            com.rafiullah.rafinet.core.model.Level1Protocol.SSH -> TunnelProtocol.SSH_TLS
            com.rafiullah.rafinet.core.model.Level1Protocol.WIREGUARD -> TunnelProtocol.WIREGUARD
            com.rafiullah.rafinet.core.model.Level1Protocol.PROXY -> when (s.proxyType) {
                com.rafiullah.rafinet.core.model.ProxyType.SOCKS5 -> TunnelProtocol.SOCKS5
                com.rafiullah.rafinet.core.model.ProxyType.SOCKS4 -> TunnelProtocol.SOCKS4
                else -> TunnelProtocol.HTTP_PROXY
            }
            com.rafiullah.rafinet.core.model.Level1Protocol.V2RAY -> TunnelProtocol.V2RAY
        }

        val existing = s.editingId?.let { id -> profiles.value.firstOrNull { it.id == id } }
        val resolvedHost = s.host.ifBlank { "127.0.0.1" }
        val preservedFingerprint = if (existing != null && existing.host == resolvedHost && existing.port == portNum) {
            existing.sshHostKeyFingerprint
        } else {
            null
        }

        val profile = ServerProfile(
            id = s.editingId ?: java.util.UUID.randomUUID().toString(),
            name = s.name.ifBlank { "Server ${s.host}" },
            host = resolvedHost,
            port = portNum,
            protocol = protocol,
            countryCode = s.countryCode.ifBlank { "US" },
            sshUser = s.sshUser.ifBlank { "root" },
            authType = s.authType,
            password = s.password.ifBlank { null },
            privateKey = s.privateKey.ifBlank { null },
            tlsEnabled = s.level1Protocol == com.rafiullah.rafinet.core.model.Level1Protocol.SSH && s.sshType != com.rafiullah.rafinet.core.model.SshType.DIRECT_SSH || (s.level1Protocol == com.rafiullah.rafinet.core.model.Level1Protocol.PROXY && s.proxyType == com.rafiullah.rafinet.core.model.ProxyType.HTTPS),
            sni = s.sni,
            customPayload = if (s.level1Protocol == com.rafiullah.rafinet.core.model.Level1Protocol.SSH && s.sshType == com.rafiullah.rafinet.core.model.SshType.SSH_HTTP_PAYLOAD) s.customPayload.ifBlank { null } else null,
            proxyType = if (s.level1Protocol == com.rafiullah.rafinet.core.model.Level1Protocol.PROXY) s.proxyType.name else "SOCKS5",
            proxyUsername = s.proxyUser.ifBlank { null },
            proxyPassword = s.proxyPass.ifBlank { null },
            wgPrivateKey = s.wgPrivateKey.ifBlank { null },
            wgPublicKey = s.wgPublicKey.ifBlank { null },
            wgPeerEndpoint = s.wgPeerEndpoint.ifBlank { null },
            wgInterfaceAddress = s.wgInterfaceAddress,
            wgInterfaceDns = s.wgInterfaceDns,
            isFavorite = s.isFavorite,
            sshHostKeyFingerprint = preservedFingerprint
        )

        saveProfile(profile)
        navigateTo(Screen.SERVERS)
    }

    fun checkRealLocation() {
        _isCheckingLocation.value = true
        _locationCheckResult.value = null
        mockLocationManager.checkCurrentLocation { res ->
            _locationCheckResult.value = res
            _isCheckingLocation.value = false
        }
    }

    fun importProfileFromString(text: String): ServerProfile? {
        val profile = com.rafiullah.rafinet.core.security.QrCodeHelper.parseUriToProfile(text)
        if (profile != null) {
            saveProfile(profile)
        }
        return profile
    }

    fun importBulkProfiles(text: String): Int {
        var count = 0
        for (line in text.lines()) {
            val trimmed = line.trim()
            if (trimmed.isNotBlank()) {
                val profile = com.rafiullah.rafinet.core.security.QrCodeHelper.parseUriToProfile(trimmed)
                if (profile != null) {
                    viewModelScope.launch {
                        profileRepository.saveProfile(profile)
                    }
                    count++
                }
            }
        }
        return count
    }

    suspend fun importSubscriptionFromUrl(rawUrl: String): Result<Int> = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Subscription URL must use HTTPS"))
        }
        return@withContext try {
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val request = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", "RafiNet/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@use Result.failure(IllegalStateException("HTTP ${response.code}"))
                }
                val rawBody = response.body?.string()?.trim().orEmpty()
                if (rawBody.isBlank()) {
                    return@use Result.failure(IllegalStateException("Empty subscription response"))
                }
                val decoded = if (!rawBody.contains("://") && !rawBody.startsWith("[Interface]")) {
                    try {
                        String(android.util.Base64.decode(rawBody, android.util.Base64.DEFAULT), Charsets.UTF_8)
                    } catch (_: Exception) {
                        rawBody
                    }
                } else {
                    rawBody
                }
                val imported = mutableListOf<ServerProfile>()
                for (line in decoded.lines()) {
                    val trimmed = line.trim()
                    if (trimmed.isNotBlank()) {
                        com.rafiullah.rafinet.core.security.QrCodeHelper.parseUriToProfile(trimmed)?.let {
                            profileRepository.saveProfile(it)
                            imported.add(it)
                        }
                    }
                }
                Result.success(imported.size)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun importProfileFromUri(context: android.content.Context, uri: android.net.Uri): ServerProfile? {
        return try {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader().readText()
            } ?: return null
            importProfileFromString(content)
        } catch (_: Exception) {
            null
        }
    }

    fun exportAllProfilesToJson(includeSecrets: Boolean): String {
        return com.rafiullah.rafinet.core.security.QrCodeHelper.exportProfilesToJson(profiles.value, includeSecrets)
    }

    fun exportWireGuardConf(profile: ServerProfile): String {
        return com.rafiullah.rafinet.core.tunnel.wireguard.WireGuardConfigHelper.toConf(profile)
    }

    fun setNotificationPermissionState(asked: Boolean, denied: Boolean) {
        viewModelScope.launch {
            settingsRepository.setNotificationPermissionState(asked, denied)
        }
    }

    fun setLockdownReminderDismissed(dismissed: Boolean) {
        viewModelScope.launch {
            settingsRepository.setLockdownReminderDismissed(dismissed)
        }
    }

    fun setLocationPermissionDenied(denied: Boolean) {
        viewModelScope.launch {
            settingsRepository.setLocationPermissionDenied(denied)
        }
    }

    private val _publicIp = MutableStateFlow<String?>(null)
    val publicIp: StateFlow<String?> = _publicIp.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledApp>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _leakTestResult = MutableStateFlow<LeakTestResult?>(null)
    val leakTestResult: StateFlow<LeakTestResult?> = _leakTestResult.asStateFlow()

    private val _isTestingLeak = MutableStateFlow(false)
    val isTestingLeak: StateFlow<Boolean> = _isTestingLeak.asStateFlow()

    private val _isAlwaysOnActive = MutableStateFlow(false)
    val isAlwaysOnActive: StateFlow<Boolean> = _isAlwaysOnActive.asStateFlow()

    private val _isLockdownActive = MutableStateFlow(false)
    val isLockdownActive: StateFlow<Boolean> = _isLockdownActive.asStateFlow()

    init {
        viewModelScope.launch {
            combine(profiles, settingsRepository.selectedServerIdFlow) { list, savedId ->
                Pair(list, savedId)
            }.collect { (list, savedId) ->
                if (list.isEmpty()) {
                    _activeProfile.value = null
                    return@collect
                }
                if (savedId == "auto") {
                    val current = _activeProfile.value
                    if (current == null || !list.any { it.id == current.id }) {
                        _activeProfile.value = list.firstOrNull { it.isFavorite } ?: list.first()
                    }
                } else {
                    val matched = list.firstOrNull { it.id == savedId }
                    if (matched != null) {
                        _activeProfile.value = matched
                    } else {
                        // Profile no longer exists; fall back to Auto
                        settingsRepository.setSelectedServerId("auto")
                        _activeProfile.value = list.firstOrNull { it.isFavorite } ?: list.first()
                    }
                }
            }
        }

        viewModelScope.launch {
            vpnStatus
                .distinctUntilChangedBy { Triple(it.state, it.activeProfile?.id, it.connectedSince) }
                .collect { status ->
                    if (status.state == VpnState.CONNECTED) {
                        fetchPublicIp()
                    } else {
                        fetchPublicIpJob?.cancel()
                        fetchPublicIpJob = null
                        _publicIp.value = null
                    }
                }
        }

        loadInstalledApps()
    }

    fun navigateTo(screen: Screen) {
        _currentScreen.value = screen
    }

    fun selectProfile(profile: ServerProfile?) {
        _activeProfile.value = profile
        viewModelScope.launch {
            settingsRepository.setSelectedServerId(profile?.id ?: "auto")
        }
    }

    fun toggleFavorite(profileId: String) {
        viewModelScope.launch {
            profileRepository.toggleFavorite(profileId)
        }
    }

    fun saveProfile(profile: ServerProfile) {
        if (profile.isOfficial) return
        viewModelScope.launch {
            profileRepository.saveProfile(profile)
            _activeProfile.value = profile
            settingsRepository.setSelectedServerId(profile.id)
        }
    }

    fun deleteProfile(profileId: String) {
        val target = profiles.value.firstOrNull { it.id == profileId }
        if (target?.isOfficial == true) return
        viewModelScope.launch {
            profileRepository.deleteProfile(profileId)
            if (_activeProfile.value?.id == profileId) {
                settingsRepository.setSelectedServerId("auto")
                _activeProfile.value = profiles.value.firstOrNull { it.id != profileId }
            }
        }
    }

    fun updateGithubSource(repo: String, branch: String) {
        viewModelScope.launch {
            settingsRepository.setGithubSource(repo, branch)
            if (repo.isNotBlank()) {
                remoteConfigRepository.syncProfilesFromRemote()
            }
        }
    }

    fun syncOfficialServers() {
        viewModelScope.launch {
            remoteConfigRepository.syncProfilesFromRemote()
        }
    }

    fun checkForAppUpdate() {
        viewModelScope.launch {
            val repo = settings.value.githubRepo.ifBlank { com.rafiullah.rafinet.BuildConfig.GITHUB_REPO }
            appUpdateManager.checkForUpdates(repo)
        }
    }

    fun downloadAppUpdate(release: ReleaseInfo) {
        viewModelScope.launch {
            appUpdateManager.downloadAndPrepareInstall(release)
        }
    }

    fun installDownloadedUpdate(apkFile: java.io.File): Boolean {
        return appUpdateManager.launchApkInstaller(apkFile)
    }

    fun resetUpdateState() {
        appUpdateManager.resetState()
    }

    fun updateKillSwitch(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setKillSwitchEnabled(enabled)
            RafiNetVpnService.reloadSettings(getApplication())
        }
    }

    fun updateDnsOverSocks(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setRemoteDns(enabled)
            RafiNetVpnService.reloadSettings(getApplication())
        }
    }

    fun updateDnsProvider(provider: String, primary: String, secondary: String, remoteDns: Boolean = true) {
        viewModelScope.launch {
            settingsRepository.setDnsProvider(provider, primary, secondary)
            settingsRepository.setRemoteDns(remoteDns)
            RafiNetVpnService.reloadSettings(getApplication())
        }
    }

    fun trustNewHostKey(context: android.content.Context, profile: ServerProfile, newFingerprint: String) {
        viewModelScope.launch {
            profileRepository.updateHostKeyFingerprint(profile.id, newFingerprint)
            val updated = profile.copy(sshHostKeyFingerprint = newFingerprint)
            if (_activeProfile.value?.id == profile.id) {
                _activeProfile.value = updated
            }
            RafiNetVpnService.start(context, profile.id)
        }
    }

    fun cancelHostKeyMismatch(context: android.content.Context) {
        RafiNetVpnService.stop(context)
    }

    fun updateIpv6Route(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setIpv6RouteEnabled(enabled)
            RafiNetVpnService.reloadSettings(getApplication())
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun updateGpsOverride(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setOverrideGpsLocation(enabled)
            if (enabled) {
                if (vpnStatus.value.state == VpnState.CONNECTED) {
                    val profile = vpnStatus.value.activeProfile ?: activeProfile.value
                    if (!mockLocationStatus.value.isActive && profile != null) {
                        GeoIpHelper.fallbackLocationForCountryCode(profile.countryCode)?.let { initialGeo ->
                            mockLocationManager.startMocking(
                                initialGeo.latitude,
                                initialGeo.longitude,
                                initialGeo.city,
                                initialGeo.country,
                                null
                            )
                        }
                    }
                    syncMockLocationToExitNode()
                    RafiNetVpnService.reloadSettings(getApplication())
                }
            } else {
                syncMockJob?.cancel()
                syncMockJob = null
                mockLocationManager.stopMocking()
                if (vpnStatus.value.state == VpnState.CONNECTED) {
                    RafiNetVpnService.reloadSettings(getApplication())
                }
            }
        }
    }

    fun updateMockCoordinates(
        lat: Double,
        lng: Double,
        city: String? = null,
        country: String? = null,
        egressIp: String? = null
    ) {
        viewModelScope.launch {
            settingsRepository.setMockCoordinates(lat, lng)
            if (settingsRepository.getSettings().overrideGpsLocation) {
                mockLocationManager.startMocking(lat, lng, city, country, egressIp)
            }
        }
    }

    fun syncMockLocationToExitNode() {
        if (vpnStatus.value.state != VpnState.CONNECTED) return
        syncMockJob?.cancel()
        syncMockJob = viewModelScope.launch(Dispatchers.IO) {
            _isSyncingMockLocation.value = true
            try {
                val profile = vpnStatus.value.activeProfile ?: activeProfile.value
                var geo = GeoIpHelper.lookupExitNodeLocation(forceRefresh = true)
                if (geo == null) {
                    delay(600L)
                    geo = GeoIpHelper.lookupExitNodeLocation(forceRefresh = true)
                }
                if (geo == null && profile != null) {
                    val endpoint = profile.wgPeerEndpoint?.takeIf { it.isNotBlank() } ?: profile.host
                    geo = GeoIpHelper.lookupIpOrHostLocation(endpoint)
                }
                if (geo == null && profile != null) {
                    geo = GeoIpHelper.fallbackLocationForCountryCode(profile.countryCode)
                }

                withContext(Dispatchers.Main) {
                    if (geo != null && vpnStatus.value.state == VpnState.CONNECTED) {
                        if (geo.ip.isNotBlank() && geo.ip != "0.0.0.0") {
                            _publicIp.value = geo.ip
                        }
                        if (settingsRepository.getSettings().overrideGpsLocation) {
                            settingsRepository.setMockCoordinates(geo.latitude, geo.longitude)
                            mockLocationManager.startMocking(
                                geo.latitude,
                                geo.longitude,
                                geo.city,
                                geo.country,
                                geo.ip.takeIf { it != "0.0.0.0" }
                            )
                        }
                    } else if (geo == null) {
                        com.rafiullah.rafinet.core.location.MockLocationService.reportError(
                            "Could not look up VPN IP location; check connection and tap Sync"
                        )
                    }
                }
            } finally {
                _isSyncingMockLocation.value = false
            }
        }
    }

    fun ensureMockLocationActiveOnResume() {
        val currentSettings = settings.value
        if (!currentSettings.overrideGpsLocation) return
        if (vpnStatus.value.state != VpnState.CONNECTED) return
        if (!mockLocationStatus.value.isActive || mockLocationStatus.value.latitude == 0.0) {
            syncMockLocationToExitNode()
        }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(completed)
        }
    }

    fun updateSplitTunnelSettings(mode: SplitTunnelMode, packages: Set<String>) {
        viewModelScope.launch {
            settingsRepository.setSplitTunnelSettings(mode, packages)
            RafiNetVpnService.reloadSettings(getApplication())
        }
    }

    fun pingAllProfiles() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = profiles.value
            for (p in list) {
                val latency = PingHelper.pingServer(p)
                profileRepository.updateLatency(p.id, latency)
            }
        }
    }

    fun runLeakTest() {
        if (_isTestingLeak.value) return
        _isTestingLeak.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val result = LeakTestHelper.runTest(vpnStatus.value.state == VpnState.CONNECTED)
            _leakTestResult.value = result
            _isTestingLeak.value = false
        }
    }

    fun saveSpeedTestResult(result: SpeedTestResultEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.speedTestDao().insertSpeedTest(result)
        }
    }

    fun clearSpeedTestHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.speedTestDao().clearHistory()
        }
    }

    private fun fetchPublicIp() {
        fetchPublicIpJob?.cancel()
        fetchPublicIpJob = viewModelScope.launch(Dispatchers.IO) {
            delay(350L)
            var geo = GeoIpHelper.lookupExitNodeLocation(forceRefresh = true)
            if (geo == null) {
                delay(700L)
                geo = GeoIpHelper.lookupExitNodeLocation(forceRefresh = true)
            }
            val profile = vpnStatus.value.activeProfile ?: activeProfile.value
            if (geo == null && profile != null) {
                val endpoint = profile.wgPeerEndpoint?.takeIf { it.isNotBlank() } ?: profile.host
                geo = GeoIpHelper.lookupIpOrHostLocation(endpoint)
            }
            withContext(Dispatchers.Main) {
                _publicIp.value = geo?.ip?.takeIf { it != "0.0.0.0" }
                if (geo != null && settingsRepository.getSettings().overrideGpsLocation) {
                    updateMockCoordinates(
                        geo.latitude,
                        geo.longitude,
                        geo.city,
                        geo.country,
                        geo.ip.takeIf { it != "0.0.0.0" }
                    )
                }
            }
        }
    }

    private fun loadInstalledApps() {
        _isLoadingApps.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val pm = getApplication<Application>().packageManager
            val installed = pm.getInstalledPackages(0)
            val appList = mutableListOf<InstalledApp>()
            for (pkg in installed) {
                if (pkg.packageName == getApplication<Application>().packageName) continue
                val label = pkg.applicationInfo?.loadLabel(pm)?.toString() ?: pkg.packageName
                val isSystem = (pkg.applicationInfo?.flags ?: 0) and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
                appList.add(InstalledApp(pkg.packageName, label, isSystem))
            }
            appList.sortBy { it.appName.lowercase() }
            withContext(Dispatchers.Main) {
                _installedApps.value = appList
                _isLoadingApps.value = false
            }
        }
    }

    fun checkSystemKillSwitch() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val cr = getApplication<Application>().contentResolver
                val alwaysOnPkg = Settings.Secure.getString(cr, "always_on_vpn_app")
                val lockdown = Settings.Secure.getInt(cr, "always_on_vpn_lockdown", 0)
                _isAlwaysOnActive.value = (alwaysOnPkg == getApplication<Application>().packageName)
                _isLockdownActive.value = (alwaysOnPkg == getApplication<Application>().packageName && lockdown == 1)
            }
        } catch (_: Exception) {}
    }

    fun getVpnSettingsIntent(): Intent {
        return Intent("android.net.vpn.SETTINGS")
    }

    fun getBatteryOptimizationIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = getApplication<Application>().getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                pm.isIgnoringBatteryOptimizations(getApplication<Application>().packageName)
            } else true
        } catch (_: Exception) { true }
    }
}
