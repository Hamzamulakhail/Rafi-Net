package com.rafiullah.rafinet.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.rafiullah.rafinet.core.model.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

class MockLocationManager(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val appOpsManager = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    val status: StateFlow<MockLocationStatus> = MockLocationService.statusState

    val mockActiveSince: Long
        get() = status.value.activeSince

    val lastError: String?
        get() = status.value.lastError

    fun hasLocationPermission(): Boolean {
        return hasFineLocationPermission() ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isDeveloperOptionsEnabled(): Boolean {
        return try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error checking developer options: ${e.message}")
            false
        }
    }

    fun isMockLocationAppSelected(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val mode = appOpsManager.noteOpNoThrow(
                    AppOpsManager.OPSTR_MOCK_LOCATION,
                    android.os.Process.myUid(),
                    context.packageName
                )
                mode == AppOpsManager.MODE_ALLOWED
            } else {
                Settings.Secure.getString(context.contentResolver, "mock_location") == "1"
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed checking mock location permission: ${e.message}")
            false
        }
    }

    fun startMocking(lat: Double?, lng: Double?) {
        startMocking(lat, lng, city = null, country = null, egressIp = null)
    }

    fun startMocking(
        lat: Double?,
        lng: Double?,
        city: String? = null,
        country: String? = null,
        egressIp: String? = null
    ) {
        if (lat == null || lng == null || (lat == 0.0 && lng == 0.0)) {
            AppLogger.i(TAG, "Mock location requested with empty coordinates; waiting for validated geo-IP.")
            return
        }
        if (!hasLocationPermission()) {
            AppLogger.w(TAG, "Mock location deferred: location permission not granted.")
            MockLocationService.reportError("Precise location permission required for GPS spoofing")
            return
        }

        // Update live target first; if service is already running, it applies in-memory immediately
        // without risking ForegroundServiceStartNotAllowedException from background.
        MockLocationService.updateTarget(lat, lng, city, country, egressIp)
        if (MockLocationService.statusState.value.isActive) {
            AppLogger.i(TAG, "Updated live mock location target to $lat, $lng (${city ?: "-"}, ${country ?: "-"})")
            return
        }

        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_START_MOCK
            putExtra(MockLocationService.EXTRA_LATITUDE, lat)
            putExtra(MockLocationService.EXTRA_LONGITUDE, lng)
            city?.let { putExtra(MockLocationService.EXTRA_CITY, it) }
            country?.let { putExtra(MockLocationService.EXTRA_COUNTRY, it) }
            egressIp?.let { putExtra(MockLocationService.EXTRA_EGRESS_IP, it) }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "MockLocationService start blocked in current state: ${e.message}")
            MockLocationService.reportError("Open RafiNet once in foreground to activate GPS spoofing")
        }
    }

    fun startMocking(
        scope: CoroutineScope,
        lat: Double?,
        lng: Double?,
        city: String? = null,
        country: String? = null,
        egressIp: String? = null
    ) {
        startMocking(lat, lng, city, country, egressIp)
    }

    fun stopMocking() {
        val intent = Intent(context, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_STOP_MOCK
        }
        try {
            context.startService(intent)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed stopping MockLocationService: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun checkRealLocation(onResult: (fusedLat: Double, fusedLng: Double, isMock: Boolean, match: Boolean, error: String?) -> Unit) {
        if (!hasLocationPermission()) {
            onResult(0.0, 0.0, false, false, "Location permission required to verify GPS")
            return
        }
        try {
            fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { currentLoc ->
                    if (currentLoc != null) {
                        reportVerifiedLocation(currentLoc, onResult)
                    } else {
                        checkLastLocationFallback(onResult)
                    }
                }
                .addOnFailureListener {
                    checkLastLocationFallback(onResult)
                }
        } catch (e: Exception) {
            onResult(0.0, 0.0, false, false, e.message)
        }
    }

    @SuppressLint("MissingPermission")
    private fun checkLastLocationFallback(
        onResult: (fusedLat: Double, fusedLng: Double, isMock: Boolean, match: Boolean, error: String?) -> Unit
    ) {
        try {
            fusedClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    reportVerifiedLocation(location, onResult)
                } else {
                    onResult(0.0, 0.0, false, false, "Last known location is null (open Google Maps briefly then retry)")
                }
            }.addOnFailureListener { e ->
                onResult(0.0, 0.0, false, false, e.message)
            }
        } catch (e: Exception) {
            onResult(0.0, 0.0, false, false, e.message)
        }
    }

    private fun reportVerifiedLocation(
        location: Location,
        onResult: (fusedLat: Double, fusedLng: Double, isMock: Boolean, match: Boolean, error: String?) -> Unit
    ) {
        val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }
        val targetStatus = status.value
        val match = if (targetStatus.isActive && targetStatus.latitude != 0.0) {
            abs(location.latitude - targetStatus.latitude) < 0.01 &&
                abs(location.longitude - targetStatus.longitude) < 0.01
        } else {
            true
        }
        onResult(location.latitude, location.longitude, isMock, match, null)
    }

    fun checkCurrentLocation(onResult: (LocationCheckResult) -> Unit) {
        checkRealLocation { fusedLat, fusedLng, isMock, match, error ->
            onResult(
                LocationCheckResult(
                    fusedLat = fusedLat,
                    fusedLng = fusedLng,
                    isMock = isMock,
                    match = match,
                    error = error
                )
            )
        }
    }

    companion object {
        private const val TAG = "MockLocationManager"
    }
}
