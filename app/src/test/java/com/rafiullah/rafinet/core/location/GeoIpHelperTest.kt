package com.rafiullah.rafinet.core.location

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rafiullah.rafinet.core.model.AppLogger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class GeoIpHelperTest {

    @Before
    fun setUp() {
        GeoIpHelper.resetStateForTests()
        AppLogger.clearLogs()
    }

    @After
    fun tearDown() {
        GeoIpHelper.resetStateForTests()
        AppLogger.clearLogs()
    }

    @Test
    fun testGeoLocationDataClass() {
        val location = GeoLocation(
            ip = "8.8.8.8",
            country = "United States",
            countryCode = "US",
            city = "Mountain View",
            latitude = 37.4056,
            longitude = -122.0775,
            isp = "Google LLC"
        )
        assertNotNull(location)
        assertEquals("8.8.8.8", location.ip)
        assertEquals("US", location.countryCode)
        assertEquals(37.4056, location.latitude, 0.0001)
    }

    @Test
    fun configuredProviders_useHttpsOnly() {
        assertTrue(GeoIpHelper.providers.isNotEmpty())
        assertTrue(GeoIpHelper.providers.all { it.startsWith("https://") })
    }

    @Test
    fun parseProviderResponse_handlesValidAndErrorPayloads() {
        val ipWhoJson = JSONObject(
            """{"success":true,"ip":"198.51.100.10","country":"Germany","country_code":"DE","city":"Frankfurt","latitude":50.1109,"longitude":8.6821,"connection":{"isp":"Example ISP"}}"""
        )
        val parsedIpWho = GeoIpHelper.parseProviderResponse("https://ipwho.is/", ipWhoJson)
        assertNotNull(parsedIpWho)
        assertEquals("DE", parsedIpWho?.countryCode)
        assertEquals("Example ISP", parsedIpWho?.isp)

        val ipWhoFail = JSONObject("""{"success":false,"message":"You've hit the monthly limit"}""")
        assertNull(GeoIpHelper.parseProviderResponse("https://ipwho.is/", ipWhoFail))

        val ipInfoJson = JSONObject(
            """{"ip":"203.0.113.5","country":"NL","city":"Amsterdam","loc":"52.3676,4.9041","org":"AS64500 Hosting"}"""
        )
        val parsedIpInfo = GeoIpHelper.parseProviderResponse("https://ipinfo.io/json", ipInfoJson)
        assertNotNull(parsedIpInfo)
        assertEquals("NL", parsedIpInfo?.countryCode)
        assertEquals(52.3676, parsedIpInfo?.latitude ?: 0.0, 0.0001)
    }

    @Test
    fun concurrentFailedLookups_coalesceAndDoNotLogErrors() = runBlocking {
        GeoIpHelper.providers = listOf("https://127.0.0.1:1/geo")

        val results = (1..3).map {
            async { GeoIpHelper.lookupExitNodeLocation() }
        }.awaitAll()

        assertTrue(results.all { it == null })
        val errorLogs = AppLogger.logFlow.value.filter { it.tag == "GeoIpHelper" && it.level == "ERROR" }
        assertTrue("Expected zero ERROR logs from GeoIpHelper on unreachable endpoints", errorLogs.isEmpty())
        assertEquals(
            1,
            AppLogger.logFlow.value.count {
                it.tag == "GeoIpHelper" && it.level == "WARN" && it.message.startsWith("All HTTPS Geo-IP providers")
            }
        )
    }

    @Test
    fun parseProviderResponse_supportsNewFallbackProvidersAndCountryCentroid() {
        val ipSbJson = JSONObject(
            """{"ip":"185.10.20.30","country":"Germany","country_code":"DE","city":"Frankfurt","latitude":50.1109,"longitude":8.6821,"isp":"Cloud Provider"}"""
        )
        val parsedIpSb = GeoIpHelper.parseProviderResponse("https://api.ip.sb/geoip", ipSbJson)
        assertNotNull(parsedIpSb)
        assertEquals("DE", parsedIpSb?.countryCode)
        assertEquals("Frankfurt", parsedIpSb?.city)
        assertEquals(50.1109, parsedIpSb?.latitude ?: 0.0, 0.0001)

        val freeIpJson = JSONObject(
            """{"ipAddress":"198.51.100.77","countryName":"United States","countryCode":"US","cityName":"Ashburn","latitude":39.0438,"longitude":-77.4874}"""
        )
        val parsedFreeIp = GeoIpHelper.parseProviderResponse("https://freeipapi.com/api/json", freeIpJson)
        assertNotNull(parsedFreeIp)
        assertEquals("US", parsedFreeIp?.countryCode)
        assertEquals("Ashburn", parsedFreeIp?.city)

        val geoJsJson = JSONObject(
            """{"ip":"203.0.113.88","country":"Netherlands","country_code":"NL","city":"Amsterdam","latitude":"52.3676","longitude":"4.9041","organization_name":"NL Transit"}"""
        )
        val parsedGeoJs = GeoIpHelper.parseProviderResponse("https://get.geojs.io/v1/ip/geo.json", geoJsJson)
        assertNotNull(parsedGeoJs)
        assertEquals("NL", parsedGeoJs?.countryCode)
        assertEquals(52.3676, parsedGeoJs?.latitude ?: 0.0, 0.0001)

        val fallbackDe = GeoIpHelper.fallbackLocationForCountryCode("de")
        assertNotNull(fallbackDe)
        assertEquals("Frankfurt", fallbackDe?.city)
        assertEquals("DE", fallbackDe?.countryCode)
    }
}
