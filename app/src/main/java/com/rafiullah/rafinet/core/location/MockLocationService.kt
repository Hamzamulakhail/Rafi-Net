package com.rafiullah.rafinet.core.location

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Task
import com.rafiullah.rafinet.MainActivity
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.core.model.AppLogger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MockLocationService : Service() {

    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        AppLogger.e(TAG, "Uncaught exception in MockLocationService: ${throwable.message}", throwable)
        reportError("Service error: ${throwable.message}")
    }
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob() + coroutineExceptionHandler)
    private var injectionJob: Job? = null

    private lateinit var locationManager: LocationManager
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    private val registeredProviders = mutableListOf<String>()

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_MOCK -> {
                stopMocking()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_MOCK -> {
                val lat = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0)
                val lng = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0)
                val city = intent.getStringExtra(EXTRA_CITY)
                val country = intent.getStringExtra(EXTRA_COUNTRY)
                val egressIp = intent.getStringExtra(EXTRA_EGRESS_IP)

                if (lat == 0.0 && lng == 0.0) {
                    AppLogger.w(TAG, "Attempted to start mock location with 0.0, 0.0 coordinates. Aborting.")
                    reportError("Invalid coordinates (0, 0)")
                    stopSelf()
                    return START_NOT_STICKY
                }

                val target = MockTarget(
                    latitude = lat,
                    longitude = lng,
                    city = city,
                    country = country,
                    egressIp = egressIp
                )
                targetFlow.value = target

                if (!startForegroundServiceWithNotification(target)) {
                    return START_NOT_STICKY
                }

                if (injectionJob?.isActive == true) {
                    updateNotification(target)
                    wakeupChannel.trySend(Unit)
                } else {
                    startMockInjection()
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundServiceWithNotification(target: MockTarget): Boolean {
        val notification = buildNotification(target)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: SecurityException) {
            AppLogger.w(TAG, "Location foreground service blocked in current permission/state: ${e.message}")
            reportError("Precise location permission and foreground app state required for GPS spoofing")
            stopSelf()
            false
        } catch (e: Exception) {
            AppLogger.w(TAG, "Foreground notification unavailable: ${e.message}")
            reportError("Foreground notification error: ${e.message}")
            stopSelf()
            false
        }
    }

    private fun updateNotification(target: MockTarget) {
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, buildNotification(target))
        } catch (_: Exception) {}
    }

    private fun buildNotification(target: MockTarget): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val placeLabel = listOfNotNull(
            target.city?.takeIf { it.isNotBlank() && it != "Unknown" },
            target.country?.takeIf { it.isNotBlank() && it != "UN" && it != "Unknown" }
        ).joinToString(", ")

        val contentText = if (placeLabel.isNotBlank()) {
            String.format(Locale.US, "%s · %.4f, %.4f", placeLabel, target.latitude, target.longitude)
        } else {
            String.format(Locale.US, "Spoofing coordinates: %.4f, %.4f", target.latitude, target.longitude)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("RafiNet GPS Protection Active")
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_stat_rafinet)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RafiNet GPS Spoofing Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps location spoofing active across all background apps"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private suspend fun enableFusedMockMode(): Pair<Boolean, String?> {
        return try {
            val result = fusedLocationClient.setMockMode(true).awaitWithTimeout(GMS_TASK_TIMEOUT_MS)
            if (result.timedOut) {
                AppLogger.w(TAG, "FusedLocationProviderClient.setMockMode(true) timed out")
                false to "Play Services location mock timed out"
            } else if (result.error != null) {
                val msg = formatMockError(result.error)
                AppLogger.w(TAG, "Failed to set FusedLocationProviderClient mock mode: $msg")
                false to msg
            } else {
                AppLogger.i(TAG, "FusedLocationProviderClient setMockMode(true) successful")
                try {
                    fusedLocationClient.flushLocations().awaitWithTimeout(800L)
                } catch (_: Exception) {}
                true to null
            }
        } catch (e: Exception) {
            val msg = formatMockError(e)
            AppLogger.w(TAG, "Exception enabling Fused mock mode: $msg")
            false to msg
        }
    }

    private fun formatMockError(e: Throwable): String {
        val raw = e.message.orEmpty()
        return when {
            e is SecurityException || raw.contains("ACCESS_FINE_LOCATION", ignoreCase = true) ->
                "Precise Location (Fine GPS) permission required by Play Services"
            raw.contains("mock", ignoreCase = true) || raw.contains("OP_MOCK_LOCATION", ignoreCase = true) || raw.contains("10:") ->
                "Select RafiNet in Developer Options -> Select mock location app"
            else -> raw.ifBlank { e.javaClass.simpleName }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMockInjection() {
        injectionJob?.cancel()
        injectionJob = serviceScope.launch {
            registeredProviders.clear()
            var lastProviderError: String? = null

            // 1. Register LocationManager test providers: remove -> add -> enable
            val targetProviders = mutableListOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                targetProviders.add(LocationManager.FUSED_PROVIDER)
            }

            for (provider in targetProviders) {
                try {
                    try {
                        locationManager.removeTestProvider(provider)
                    } catch (_: Exception) {}

                    locationManager.addTestProvider(
                        provider,
                        false, // requiresNetwork
                        false, // requiresSatellite
                        false, // requiresCell
                        false, // hasMonetaryCost
                        true,  // supportsAltitude
                        true,  // supportsSpeed
                        true,  // supportsBearing
                        Criteria.POWER_LOW,
                        Criteria.ACCURACY_FINE
                    )

                    locationManager.setTestProviderEnabled(provider, true)
                    registeredProviders.add(provider)
                    AppLogger.i(TAG, "Registered test provider: $provider")
                } catch (e: SecurityException) {
                    val msg = "Mock permission denied: Select RafiNet as mock location app in Developer Options."
                    AppLogger.w(TAG, "$msg ($provider: ${e.message})")
                    lastProviderError = msg
                } catch (e: IllegalArgumentException) {
                    if (provider == LocationManager.PASSIVE_PROVIDER && e.message?.contains("passive", ignoreCase = true) == true) {
                        AppLogger.d(TAG, "Skipping passive provider (not mockable on this device)")
                    } else {
                        AppLogger.w(TAG, "Skipping test provider $provider: ${e.message}")
                    }
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Failed to register test provider $provider: ${e.message}")
                    if (lastProviderError == null) {
                        lastProviderError = "Provider $provider error: ${e.message}"
                    }
                }
            }

            // 2. Enable FusedLocationProviderClient Mock Mode and await result
            var (fusedMockActive, fusedError) = enableFusedMockMode()

            if (!fusedMockActive && registeredProviders.isEmpty()) {
                val finalErr = fusedError ?: lastProviderError ?: "Unable to initialize GPS mock providers"
                _statusState.value = MockLocationStatus(
                    isActive = false,
                    lastError = finalErr,
                    providers = emptyList()
                )
                AppLogger.w(TAG, "No mock location providers could be activated: $finalErr")
                return@launch
            }

            val initialTarget = targetFlow.value ?: return@launch
            val activeSince = System.currentTimeMillis()
            val providerList = buildList {
                addAll(registeredProviders)
                if (fusedMockActive && !contains("fused")) add("fused")
            }

            _statusState.value = MockLocationStatus(
                isActive = true,
                activeSince = activeSince,
                latitude = initialTarget.latitude,
                longitude = initialTarget.longitude,
                egressIp = initialTarget.egressIp,
                country = initialTarget.country,
                city = initialTarget.city,
                injectedCount = 0L,
                lastError = if (!fusedMockActive) fusedError else null,
                providers = providerList
            )

            var count = 0L
            var lastInjectedTarget: MockTarget? = initialTarget

            // 3. Continuous injection loop every 500ms (or immediately upon wakeup signal)
            while (isActive) {
                val target = targetFlow.value ?: break
                if (target != lastInjectedTarget) {
                    lastInjectedTarget = target
                    updateNotification(target)
                    if (fusedMockActive) {
                        try {
                            fusedLocationClient.flushLocations().awaitWithTimeout(500L)
                        } catch (_: Exception) {}
                    }
                }

                count++
                val now = System.currentTimeMillis()
                val elapsedNanos = SystemClock.elapsedRealtimeNanos()

                // Inject into each registered LocationManager provider
                for (p in registeredProviders) {
                    try {
                        val mockLocation = buildMockLocation(p, target.latitude, target.longitude, now, elapsedNanos)
                        locationManager.setTestProviderLocation(p, mockLocation)
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Failed injecting location to $p: ${e.message}")
                    }
                }

                // Inject into FusedLocationProviderClient (required for Google Maps)
                var currentFusedErr: String? = if (!fusedMockActive) fusedError else null
                if (!fusedMockActive && count % 10L == 0L) {
                    // Periodically retry enabling Fused mock mode if it wasn't ready initially
                    val retry = enableFusedMockMode()
                    fusedMockActive = retry.first
                    fusedError = retry.second
                    currentFusedErr = fusedError
                }

                if (fusedMockActive) {
                    try {
                        val fusedLocation = buildMockLocation(
                            LocationManager.GPS_PROVIDER,
                            target.latitude,
                            target.longitude,
                            now,
                            elapsedNanos
                        )
                        val injectRes = fusedLocationClient.setMockLocation(fusedLocation).awaitWithTimeout(1200L)
                        if (injectRes.error != null) {
                            // Try re-enabling mock mode once in case Play Services reset it
                            val reEnable = enableFusedMockMode()
                            if (reEnable.first) {
                                val retryRes = fusedLocationClient.setMockLocation(fusedLocation).awaitWithTimeout(1200L)
                                if (retryRes.error != null) {
                                    currentFusedErr = formatMockError(retryRes.error)
                                    AppLogger.w(TAG, "Fused setMockLocation retry failed: $currentFusedErr")
                                } else {
                                    currentFusedErr = null
                                }
                            } else {
                                fusedMockActive = false
                                fusedError = reEnable.second
                                currentFusedErr = fusedError
                            }
                        } else {
                            currentFusedErr = null
                        }
                    } catch (e: Exception) {
                        currentFusedErr = formatMockError(e)
                        AppLogger.w(TAG, "Failed injecting to Fused client: $currentFusedErr")
                    }
                }

                val currentProviders = buildList {
                    addAll(registeredProviders)
                    if (fusedMockActive && !contains("fused")) add("fused")
                }

                _statusState.value = _statusState.value.copy(
                    isActive = true,
                    latitude = target.latitude,
                    longitude = target.longitude,
                    egressIp = target.egressIp,
                    country = target.country,
                    city = target.city,
                    injectedCount = count,
                    lastError = currentFusedErr,
                    providers = currentProviders
                )

                // Sleep up to 500ms, or wake immediately if targetFlow updated
                withTimeoutOrNull(INJECTION_INTERVAL_MS) {
                    wakeupChannel.receive()
                }
            }
        }
    }

    private fun buildMockLocation(
        provider: String,
        lat: Double,
        lng: Double,
        nowMillis: Long,
        elapsedNanos: Long
    ): Location {
        return Location(provider).apply {
            latitude = lat
            longitude = lng
            altitude = 18.0
            accuracy = 5.0f
            speed = 0.0f
            bearing = 0.0f
            time = nowMillis
            elapsedRealtimeNanos = elapsedNanos
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                bearingAccuracyDegrees = 1.0f
                verticalAccuracyMeters = 2.0f
                speedAccuracyMetersPerSecond = 0.5f
            }
        }
    }

    private fun stopMocking() {
        injectionJob?.cancel()
        injectionJob = null
        targetFlow.value = null

        try {
            fusedLocationClient.setMockMode(false)
        } catch (_: Exception) {}

        for (p in registeredProviders) {
            try {
                locationManager.setTestProviderEnabled(p, false)
                locationManager.removeTestProvider(p)
            } catch (_: Exception) {}
        }
        registeredProviders.clear()

        _statusState.value = MockLocationStatus(isActive = false)
        AppLogger.i(TAG, "MockLocationService stopped and test providers cleaned")
    }

    override fun onDestroy() {
        stopMocking()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private data class TaskOutcome<T>(
        val value: T? = null,
        val error: Throwable? = null,
        val timedOut: Boolean = false
    )

    private suspend fun <T> Task<T>.awaitWithTimeout(timeoutMs: Long): TaskOutcome<T> {
        val result = withTimeoutOrNull(timeoutMs) {
            try {
                val value = suspendCancellableCoroutine<T> { cont ->
                    addOnSuccessListener { v ->
                        if (cont.isActive) cont.resume(v)
                    }
                    addOnFailureListener { e ->
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                    addOnCanceledListener {
                        if (cont.isActive) cont.cancel()
                    }
                }
                TaskOutcome(value = value)
            } catch (e: Throwable) {
                TaskOutcome(error = e)
            }
        }
        return result ?: TaskOutcome(timedOut = true)
    }

    data class MockTarget(
        val latitude: Double,
        val longitude: Double,
        val city: String? = null,
        val country: String? = null,
        val egressIp: String? = null
    )

    companion object {
        private const val TAG = "MockLocationService"
        private const val NOTIFICATION_ID = 4041
        private const val CHANNEL_ID = "rafinet_mock_location_channel"
        private const val INJECTION_INTERVAL_MS = 500L
        private const val GMS_TASK_TIMEOUT_MS = 2000L

        const val ACTION_START_MOCK = "com.rafiullah.rafinet.ACTION_START_MOCK"
        const val ACTION_STOP_MOCK = "com.rafiullah.rafinet.ACTION_STOP_MOCK"
        const val EXTRA_LATITUDE = "extra_latitude"
        const val EXTRA_LONGITUDE = "extra_longitude"
        const val EXTRA_CITY = "extra_city"
        const val EXTRA_COUNTRY = "extra_country"
        const val EXTRA_EGRESS_IP = "extra_egress_ip"

        private val _statusState = MutableStateFlow(MockLocationStatus())
        val statusState = _statusState.asStateFlow()

        private val targetFlow = MutableStateFlow<MockTarget?>(null)
        private val wakeupChannel = Channel<Unit>(Channel.CONFLATED)

        fun updateTarget(
            lat: Double,
            lng: Double,
            city: String? = null,
            country: String? = null,
            egressIp: String? = null
        ) {
            if (lat == 0.0 && lng == 0.0) return
            targetFlow.value = MockTarget(
                latitude = lat,
                longitude = lng,
                city = city,
                country = country,
                egressIp = egressIp
            )
            if (_statusState.value.isActive) {
                _statusState.value = _statusState.value.copy(
                    latitude = lat,
                    longitude = lng,
                    city = city ?: _statusState.value.city,
                    country = country ?: _statusState.value.country,
                    egressIp = egressIp ?: _statusState.value.egressIp
                )
                wakeupChannel.trySend(Unit)
            }
        }

        fun reportError(error: String) {
            _statusState.value = _statusState.value.copy(lastError = error.ifBlank { null })
        }
    }
}
