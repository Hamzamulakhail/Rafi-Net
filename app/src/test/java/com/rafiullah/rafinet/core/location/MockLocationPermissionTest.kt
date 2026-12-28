package com.rafiullah.rafinet.core.location

import android.Manifest
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rafiullah.rafinet.RafiNetApp
import com.rafiullah.rafinet.core.model.AppLogger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MockLocationPermissionTest {

    private lateinit var app: RafiNetApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        AppLogger.clearLogs()
        MockLocationService.reportError("")
    }

    @After
    fun tearDown() {
        AppLogger.clearLogs()
    }

    @Test
    fun startMocking_withoutLocationPermission_doesNotStartServiceOrLogError() {
        Shadows.shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        val manager = MockLocationManager(app)
        assertFalse(manager.hasLocationPermission())

        manager.startMocking(52.3676, 4.9041)

        val nextService = Shadows.shadowOf(app).nextStartedService
        assertNull("MockLocationService should not start when location permission is denied", nextService)

        val errorLogs = AppLogger.logFlow.value.filter { it.level == "ERROR" }
        assertTrue("Expected zero ERROR logs when permission is missing", errorLogs.isEmpty())
    }

    @Test
    fun startMocking_withCoarseLocationPermission_startsMockLocationService() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val manager = MockLocationManager(app)
        assertTrue(manager.hasLocationPermission())

        manager.startMocking(52.3676, 4.9041)

        val startedIntent = Shadows.shadowOf(app).nextStartedService
        assertNotNull("Expected MockLocationService intent to be started", startedIntent)
        assertEquals(MockLocationService::class.java.name, startedIntent.component?.className)
        assertEquals(MockLocationService.ACTION_START_MOCK, startedIntent.action)
    }

    @Test
    fun checkRealLocation_withoutPermission_returnsClearErrorWithoutThrowing() {
        Shadows.shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        val manager = MockLocationManager(app)
        var capturedError: String? = null
        manager.checkRealLocation { _, _, _, _, err ->
            capturedError = err
        }
        assertNotNull(capturedError)
        assertTrue(capturedError!!.contains("Location permission"))
    }

    @Test
    fun mockLocationService_handlesStartCommandCleanly_andEmitsNoErrorLogs() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val controller = Robolectric.buildService(MockLocationService::class.java).create()
        val intent = Intent(app, MockLocationService::class.java).apply {
            action = MockLocationService.ACTION_START_MOCK
            putExtra(MockLocationService.EXTRA_LATITUDE, 52.3676)
            putExtra(MockLocationService.EXTRA_LONGITUDE, 4.9041)
        }

        controller.get().onStartCommand(intent, 0, 1)

        val fgsErrors = AppLogger.logFlow.value.toList().filter {
            it.tag == "MockLocationService" && it.level == "ERROR" && it.message.contains("startForeground")
        }
        assertTrue("Expected zero startForeground ERROR logs", fgsErrors.isEmpty())
        controller.destroy()
    }

    @Test
    fun finePermissionCheck_distinguishesCoarseFromFine_andStartAcceptsMetadata() {
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val manager = MockLocationManager(app)
        assertTrue(manager.hasLocationPermission())
        assertFalse(manager.hasFineLocationPermission())

        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(manager.hasFineLocationPermission())

        manager.startMocking(50.1109, 8.6821, city = "Frankfurt", country = "Germany", egressIp = "198.51.100.10")
        val startedIntent = Shadows.shadowOf(app).nextStartedService
        assertNotNull(startedIntent)
        assertEquals(50.1109, startedIntent.getDoubleExtra(MockLocationService.EXTRA_LATITUDE, 0.0), 0.0001)
        assertEquals(8.6821, startedIntent.getDoubleExtra(MockLocationService.EXTRA_LONGITUDE, 0.0), 0.0001)
        assertEquals("Frankfurt", startedIntent.getStringExtra(MockLocationService.EXTRA_CITY))
        assertEquals("Germany", startedIntent.getStringExtra(MockLocationService.EXTRA_COUNTRY))
        assertEquals("198.51.100.10", startedIntent.getStringExtra(MockLocationService.EXTRA_EGRESS_IP))
    }
}
