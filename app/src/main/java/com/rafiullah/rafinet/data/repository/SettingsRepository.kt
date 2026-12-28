package com.rafiullah.rafinet.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.rafiullah.rafinet.core.model.ProtocolSelection
import com.rafiullah.rafinet.core.model.SplitTunnelMode
import com.rafiullah.rafinet.core.model.ThemeMode
import com.rafiullah.rafinet.core.model.TunnelSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext ?: context
    private val dataStore: DataStore<Preferences> = getOrCreateDataStore(appContext)

    companion object {
        private const val DATASTORE_NAME = "rafinet_settings"
        private val instances = ConcurrentHashMap<String, DataStore<Preferences>>()

        private fun getOrCreateDataStore(context: Context): DataStore<Preferences> {
            val file = context.preferencesDataStoreFile(DATASTORE_NAME)
            val key = try {
                file.canonicalPath
            } catch (_: Exception) {
                file.absolutePath
            }
            return instances.computeIfAbsent(key) {
                PreferenceDataStoreFactory.create(
                    produceFile = { file }
                )
            }
        }
    }

    private val KEY_DEMO_CLEANUP_DONE = booleanPreferencesKey("demo_cleanup_done_v1")
    private val KEY_KILL_SWITCH = booleanPreferencesKey("kill_switch_enabled")
    private val KEY_AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
    private val KEY_AUTO_BOOT = booleanPreferencesKey("auto_connect_on_boot")
    private val KEY_AUTO_UNTRUSTED_WIFI = booleanPreferencesKey("auto_connect_untrusted_wifi")
    private val KEY_AUTO_FAILOVER = booleanPreferencesKey("auto_failover")
    private val KEY_REMOTE_DNS = booleanPreferencesKey("remote_dns_over_socks")
    private val KEY_DNS_PROVIDER = stringPreferencesKey("dns_provider")
    private val KEY_DNS_SERVER = stringPreferencesKey("dns_server")
    private val KEY_SECONDARY_DNS_SERVER = stringPreferencesKey("secondary_dns_server")
    private val KEY_IPV6_ROUTE = booleanPreferencesKey("ipv6_route_enabled")
    private val KEY_MTU = intPreferencesKey("mtu")
    private val KEY_USE_SMALL_PACKETS = booleanPreferencesKey("use_small_packets")
    private val KEY_SOCKS_PORT = intPreferencesKey("socks_port")
    private val KEY_SSH_KEEPALIVE = intPreferencesKey("ssh_keepalive")
    private val KEY_SPLIT_MODE = stringPreferencesKey("split_tunnel_mode")
    private val KEY_SPLIT_PACKAGES = stringSetPreferencesKey("split_tunnel_packages")
    private val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
    private val KEY_PREVENT_SCREENSHOTS = booleanPreferencesKey("prevent_screenshots")
    private val KEY_DISCOVER_LAN = booleanPreferencesKey("discover_on_lan")
    private val KEY_OVERRIDE_GPS = booleanPreferencesKey("override_gps_location")
    private val KEY_MOCK_LATITUDE = doublePreferencesKey("mock_latitude")
    private val KEY_MOCK_LONGITUDE = doublePreferencesKey("mock_longitude")
    private val KEY_ROTATING_IP = booleanPreferencesKey("use_rotating_ip")
    private val KEY_ROTATING_INTERVAL = intPreferencesKey("rotating_ip_interval")
    private val KEY_PROTOCOL_SELECTION = stringPreferencesKey("protocol_selection")
    private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    private val KEY_LANGUAGE = stringPreferencesKey("language_code")
    private val KEY_ONBOARDING = booleanPreferencesKey("is_onboarding_completed")
    private val KEY_ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
    private val KEY_NOTIFICATION_ASKED = booleanPreferencesKey("notification_permission_asked")
    private val KEY_NOTIFICATION_DENIED = booleanPreferencesKey("notification_permission_denied")
    private val KEY_LOCKDOWN_DISMISSED = booleanPreferencesKey("lockdown_reminder_dismissed")
    private val KEY_LOCATION_DENIED = booleanPreferencesKey("location_permission_denied")
    private val KEY_GITHUB_REPO = stringPreferencesKey("github_repo")
    private val KEY_GITHUB_BRANCH = stringPreferencesKey("github_branch")
    private val KEY_LAST_REMOTE_SYNC = longPreferencesKey("last_remote_sync_ms")
    private val KEY_REMOTE_ANNOUNCEMENT = stringPreferencesKey("remote_announcement")
    private val KEY_REMOTE_MIN_VERSION = intPreferencesKey("remote_min_version_code")

    val settingsFlow: Flow<TunnelSettings> = dataStore.data.map { prefs ->
        TunnelSettings(
            killSwitchEnabled = prefs[KEY_KILL_SWITCH] ?: true,
            autoReconnect = prefs[KEY_AUTO_RECONNECT] ?: true,
            autoConnectOnBoot = prefs[KEY_AUTO_BOOT] ?: false,
            autoConnectUntrustedWifi = prefs[KEY_AUTO_UNTRUSTED_WIFI] ?: false,
            autoFailover = prefs[KEY_AUTO_FAILOVER] ?: false,
            remoteDnsOverSocks = prefs[KEY_REMOTE_DNS] ?: true,
            dnsServer = prefs[KEY_DNS_SERVER] ?: "1.1.1.1",
            secondaryDnsServer = prefs[KEY_SECONDARY_DNS_SERVER] ?: "8.8.8.8",
            ipv6RouteEnabled = prefs[KEY_IPV6_ROUTE] ?: true,
            mtu = prefs[KEY_MTU] ?: 1420,
            useSmallPackets = prefs[KEY_USE_SMALL_PACKETS] ?: false,
            socksPort = prefs[KEY_SOCKS_PORT] ?: 10808,
            sshKeepAliveIntervalSeconds = prefs[KEY_SSH_KEEPALIVE] ?: 15,
            splitTunnelMode = try {
                SplitTunnelMode.valueOf(prefs[KEY_SPLIT_MODE] ?: SplitTunnelMode.ALL.name)
            } catch (e: Exception) {
                SplitTunnelMode.ALL
            },
            splitTunnelPackages = prefs[KEY_SPLIT_PACKAGES] ?: emptySet(),
            biometricLockEnabled = prefs[KEY_BIOMETRIC_LOCK] ?: false,
            preventScreenshots = prefs[KEY_PREVENT_SCREENSHOTS] ?: false,
            discoverOnLan = prefs[KEY_DISCOVER_LAN] ?: true,
            overrideGpsLocation = prefs[KEY_OVERRIDE_GPS] ?: false,
            mockLatitude = prefs[KEY_MOCK_LATITUDE],
            mockLongitude = prefs[KEY_MOCK_LONGITUDE],
            dnsProvider = prefs[KEY_DNS_PROVIDER] ?: "Cloudflare",
            useRotatingIp = prefs[KEY_ROTATING_IP] ?: false,
            rotatingIpIntervalMinutes = prefs[KEY_ROTATING_INTERVAL] ?: 10,
            protocolSelection = try {
                ProtocolSelection.valueOf(prefs[KEY_PROTOCOL_SELECTION] ?: ProtocolSelection.AUTO.name)
            } catch (e: Exception) {
                ProtocolSelection.AUTO
            },
            themeMode = try {
                ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.DARK.name)
            } catch (e: Exception) {
                ThemeMode.DARK
            },
            languageCode = prefs[KEY_LANGUAGE] ?: "en",
            isOnboardingCompleted = prefs[KEY_ONBOARDING] ?: false,
            notificationPermissionAsked = prefs[KEY_NOTIFICATION_ASKED] ?: false,
            notificationPermissionDenied = prefs[KEY_NOTIFICATION_DENIED] ?: false,
            lockdownReminderDismissed = prefs[KEY_LOCKDOWN_DISMISSED] ?: false,
            locationPermissionDenied = prefs[KEY_LOCATION_DENIED] ?: false,
            githubRepo = prefs[KEY_GITHUB_REPO] ?: "",
            githubBranch = prefs[KEY_GITHUB_BRANCH] ?: "main",
            lastRemoteSyncMs = prefs[KEY_LAST_REMOTE_SYNC] ?: 0L,
            remoteAnnouncement = prefs[KEY_REMOTE_ANNOUNCEMENT] ?: "",
            remoteMinVersionCode = prefs[KEY_REMOTE_MIN_VERSION] ?: 0
        )
    }

    suspend fun getSettings(): TunnelSettings = settingsFlow.first()

    val onboardingDoneFlow: Flow<Boolean?> = dataStore.data
        .map { prefs -> prefs[KEY_ONBOARDING] }
        .catch { emit(false) }

    val selectedServerIdFlow: Flow<String> = dataStore.data
        .map { prefs -> prefs[KEY_ACTIVE_PROFILE_ID] ?: "auto" }
        .catch { emit("auto") }

    suspend fun setSelectedServerId(id: String) {
        dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_PROFILE_ID] = id
        }
    }

    val activeProfileIdFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_PROFILE_ID]
    }

    suspend fun setActiveProfileId(id: String) {
        setSelectedServerId(id)
    }

    suspend fun setKillSwitchEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_KILL_SWITCH] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_RECONNECT] = enabled }
    }

    suspend fun setAutoConnectOnBoot(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_BOOT] = enabled }
    }

    suspend fun setAutoConnectUntrustedWifi(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_UNTRUSTED_WIFI] = enabled }
    }

    suspend fun setAutoFailover(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_FAILOVER] = enabled }
    }

    suspend fun setRemoteDns(enabled: Boolean) {
        dataStore.edit { it[KEY_REMOTE_DNS] = enabled }
    }

    suspend fun setDnsServers(primary: String, secondary: String) {
        dataStore.edit {
            it[KEY_DNS_SERVER] = primary
            it[KEY_SECONDARY_DNS_SERVER] = secondary
        }
    }

    suspend fun setIpv6RouteEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_IPV6_ROUTE] = enabled }
    }

    suspend fun setMtu(mtu: Int) {
        dataStore.edit { it[KEY_MTU] = mtu }
    }

    suspend fun setUseSmallPackets(enabled: Boolean) {
        dataStore.edit { it[KEY_USE_SMALL_PACKETS] = enabled }
    }

    suspend fun setSplitTunnelSettings(mode: SplitTunnelMode, packages: Set<String>) {
        dataStore.edit {
            it[KEY_SPLIT_MODE] = mode.name
            it[KEY_SPLIT_PACKAGES] = packages
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setPreventScreenshots(enabled: Boolean) {
        dataStore.edit { it[KEY_PREVENT_SCREENSHOTS] = enabled }
    }

    suspend fun setDiscoverOnLan(enabled: Boolean) {
        dataStore.edit { it[KEY_DISCOVER_LAN] = enabled }
    }

    suspend fun setDnsProvider(provider: String, primary: String, secondary: String) {
        dataStore.edit {
            it[KEY_DNS_PROVIDER] = provider
            it[KEY_DNS_SERVER] = primary
            it[KEY_SECONDARY_DNS_SERVER] = secondary
        }
    }

    suspend fun setOverrideGpsLocation(enabled: Boolean, lat: Double? = null, lng: Double? = null) {
        dataStore.edit {
            it[KEY_OVERRIDE_GPS] = enabled
            if (lat != null && lng != null) {
                it[KEY_MOCK_LATITUDE] = lat
                it[KEY_MOCK_LONGITUDE] = lng
            }
        }
    }

    suspend fun setMockCoordinates(lat: Double, lng: Double) {
        dataStore.edit {
            it[KEY_MOCK_LATITUDE] = lat
            it[KEY_MOCK_LONGITUDE] = lng
        }
    }

    suspend fun setUseRotatingIp(enabled: Boolean, intervalMinutes: Int = 10) {
        dataStore.edit {
            it[KEY_ROTATING_IP] = enabled
            it[KEY_ROTATING_INTERVAL] = intervalMinutes
        }
    }

    suspend fun setProtocolSelection(protocol: ProtocolSelection) {
        dataStore.edit { it[KEY_PROTOCOL_SELECTION] = protocol.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setLanguageCode(code: String) {
        dataStore.edit { it[KEY_LANGUAGE] = code }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING] = completed }
    }

    suspend fun setNotificationPermissionState(asked: Boolean, denied: Boolean) {
        dataStore.edit {
            it[KEY_NOTIFICATION_ASKED] = asked
            it[KEY_NOTIFICATION_DENIED] = denied
        }
    }

    suspend fun setLockdownReminderDismissed(dismissed: Boolean) {
        dataStore.edit {
            it[KEY_LOCKDOWN_DISMISSED] = dismissed
        }
    }

    suspend fun setLocationPermissionDenied(denied: Boolean) {
        dataStore.edit {
            it[KEY_LOCATION_DENIED] = denied
        }
    }

    suspend fun setGithubSource(repo: String, branch: String = "main") {
        dataStore.edit {
            it[KEY_GITHUB_REPO] = repo.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/')
            it[KEY_GITHUB_BRANCH] = branch.trim().ifBlank { "main" }
        }
    }

    suspend fun updateRemoteSyncMeta(timestampMs: Long, announcement: String, minVersionCode: Int) {
        dataStore.edit {
            it[KEY_LAST_REMOTE_SYNC] = timestampMs
            it[KEY_REMOTE_ANNOUNCEMENT] = announcement
            it[KEY_REMOTE_MIN_VERSION] = minVersionCode
        }
    }

    suspend fun isDemoCleanupDone(): Boolean =
        dataStore.data.first()[KEY_DEMO_CLEANUP_DONE] ?: false

    suspend fun markDemoCleanupDone() {
        dataStore.edit { it[KEY_DEMO_CLEANUP_DONE] = true }
    }
}
