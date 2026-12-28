package com.rafiullah.rafinet

import android.app.Application
import com.rafiullah.rafinet.core.database.RafiNetDatabase
import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.CrashHandler
import com.rafiullah.rafinet.core.security.KeystoreStorage
import com.rafiullah.rafinet.core.update.AppUpdateManager
import com.rafiullah.rafinet.core.vpn.killswitch.KillSwitchManager
import com.rafiullah.rafinet.data.remote.RemoteConfigRepository
import com.rafiullah.rafinet.data.remote.RemoteConfigRepositoryImpl
import com.rafiullah.rafinet.data.repository.ServerProfileRepository
import com.rafiullah.rafinet.data.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

class RafiNetApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: RafiNetDatabase
        private set
    lateinit var keystoreStorage: KeystoreStorage
        private set
    lateinit var profileRepository: ServerProfileRepository
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var killSwitchManager: KillSwitchManager
        private set
    lateinit var remoteConfigRepository: RemoteConfigRepository
        private set
    lateinit var appUpdateManager: AppUpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        setupBouncyCastle()
        CrashHandler.init(this)

        try {
            database = RafiNetDatabase.getInstance(this)
        } catch (t: Throwable) {
            AppLogger.e(TAG, "Fatal: Database initialization failed", t)
        }

        try {
            keystoreStorage = KeystoreStorage()
            profileRepository = ServerProfileRepository(database, keystoreStorage)
            settingsRepository = SettingsRepository(this)
            killSwitchManager = KillSwitchManager(this)
            remoteConfigRepository = RemoteConfigRepositoryImpl(profileRepository, settingsRepository)
            appUpdateManager = AppUpdateManager(this)

            appScope.launch {
                try {
                    if (!settingsRepository.isDemoCleanupDone()) {
                        profileRepository.cleanupDemoProfiles()
                        settingsRepository.markDemoCleanupDone()
                    }
                    AppLogger.i(TAG, "Loaded ${profileRepository.getAllProfiles().size} profiles")

                    // Automatically sync official servers on startup (no sign-in needed)
                    val repo = settingsRepository.getSettings().githubRepo
                        .ifBlank { BuildConfig.GITHUB_REPO }
                    if (repo.isNotBlank()) {
                        remoteConfigRepository.syncProfilesFromRemote()
                    }
                } catch (t: Throwable) {
                    AppLogger.e(TAG, "Startup check failed: ${t.message}", t)
                }
            }
        } catch (t: Throwable) {
            AppLogger.e(TAG, "Error initializing repositories in Application: ${t.message}", t)
            if (!::keystoreStorage.isInitialized) keystoreStorage = KeystoreStorage()
            if (!::profileRepository.isInitialized) profileRepository = ServerProfileRepository(database, keystoreStorage)
            if (!::settingsRepository.isInitialized) settingsRepository = SettingsRepository(this)
            if (!::killSwitchManager.isInitialized) killSwitchManager = KillSwitchManager(this)
            if (!::remoteConfigRepository.isInitialized) remoteConfigRepository = RemoteConfigRepositoryImpl(profileRepository, settingsRepository)
            if (!::appUpdateManager.isInitialized) appUpdateManager = AppUpdateManager(this)
        }

        AppLogger.i(TAG, "RafiNet Application initialized")
    }

    private fun setupBouncyCastle() {
        try {
            val provider = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME)
            if (provider != null) {
                Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
            }
            Security.insertProviderAt(BouncyCastleProvider(), 1)
            AppLogger.d(TAG, "BouncyCastle security provider (re)installed at position 1")
        } catch (t: Throwable) {
            AppLogger.w(TAG, "BouncyCastle provider installation failed: ${t.message}")
        }
    }

    companion object {
        private const val TAG = "RafiNetApp"
        var instance: RafiNetApp? = null
            private set
    }
}
