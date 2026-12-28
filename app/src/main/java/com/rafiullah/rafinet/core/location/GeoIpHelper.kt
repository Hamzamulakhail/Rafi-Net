package com.rafiullah.rafinet.core.location

import com.rafiullah.rafinet.core.model.AppLogger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GeoLocation(
    val ip: String,
    val country: String,
    val countryCode: String,
    val city: String,
    val latitude: Double,
    val longitude: Double,
    val isp: String
)

object GeoIpHelper {
    private const val TAG = "GeoIpHelper"
    private const val FAILURE_COOLDOWN_MS = 10_000L

    // Evict idle connections immediately so post-VPN lookups never reuse pre-VPN sockets
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
        .build()

    // HTTPS providers only
    internal var providers: List<String> = defaultProviders()

    private fun defaultProviders(): List<String> = listOf(
        "https://ipwho.is/",
        "https://ipinfo.io/json",
        "https://api.ip.sb/geoip",
        "https://freeipapi.com/api/json",
        "https://get.geojs.io/v1/ip/geo.json",
        "https://ipapi.co/json/"
    )

    private val requestLock = Any()
    private var inFlightLookup: CompletableDeferred<GeoLocation?>? = null
    private var lastFailureTimestampMs: Long = 0L

    internal fun resetStateForTests() {
        synchronized(requestLock) {
            inFlightLookup = null
            lastFailureTimestampMs = 0L
            providers = defaultProviders()
        }
    }

    suspend fun lookupExitNodeLocation(forceRefresh: Boolean = false): GeoLocation? {
        val (deferred, isLeader) = synchronized(requestLock) {
            val active = inFlightLookup
            if (active != null && !active.isCompleted) {
                return@synchronized active to false
            }
            val now = System.currentTimeMillis()
            if (!forceRefresh && lastFailureTimestampMs > 0L && (now - lastFailureTimestampMs) < FAILURE_COOLDOWN_MS) {
                return null
            }
            val created = CompletableDeferred<GeoLocation?>()
            inFlightLookup = created
            created to true
        }

        if (!isLeader) {
            return deferred.await()
        }

        val result = try {
            performLookupAcrossProviders(providers)
        } finally {
            synchronized(requestLock) {
                if (inFlightLookup === deferred) {
                    inFlightLookup = null
                }
            }
        }
        deferred.complete(result)
        return result
    }

    suspend fun lookupIpOrHostLocation(hostOrEndpoint: String): GeoLocation? = withContext(Dispatchers.IO) {
        val cleanHost = hostOrEndpoint
            .trim()
            .substringBefore(":")
            .removePrefix("[")
            .removeSuffix("]")
        if (cleanHost.isBlank() || cleanHost == "127.0.0.1" || cleanHost == "localhost") {
            return@withContext null
        }

        val targetIp = try {
            InetAddress.getByName(cleanHost).hostAddress
        } catch (_: Exception) {
            cleanHost
        } ?: return@withContext null

        val ipEndpoints = listOf(
            "https://ipwho.is/$targetIp",
            "https://ipinfo.io/$targetIp/json",
            "https://api.ip.sb/geoip/$targetIp"
        )
        performLookupAcrossProviders(ipEndpoints, recordGlobalFailure = false)
    }

    fun fallbackLocationForCountryCode(countryCode: String, ipHint: String = "0.0.0.0"): GeoLocation? {
        val code = countryCode.trim().uppercase(Locale.US)
        val entry = COUNTRY_CENTROIDS[code] ?: return null
        return GeoLocation(
            ip = ipHint,
            country = entry.countryName,
            countryCode = code,
            city = entry.cityName,
            latitude = entry.latitude,
            longitude = entry.longitude,
            isp = "VPN Server"
        )
    }

    private suspend fun performLookupAcrossProviders(
        urls: List<String>,
        recordGlobalFailure: Boolean = true
    ): GeoLocation? = withContext(Dispatchers.IO) {
        for (url in urls) {
            for (attempt in 1..2) {
                try {
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "RafiNet-GeoIP/2.0")
                        .header("Connection", "close")
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            AppLogger.w(TAG, "Provider $url returned HTTP ${response.code} on attempt $attempt")
                            // Move directly to next provider on 4xx client/rate-limit errors
                            if (response.code in 400..499) {
                                break
                            }
                            if (attempt < 2) {
                                delay(400L)
                                continue
                            }
                            break
                        }

                        val responseBodyStr: String? = response.body?.string()
                        if (responseBodyStr.isNullOrBlank()) {
                            if (attempt < 2) {
                                delay(400L)
                                continue
                            }
                            break
                        }

                        val json = JSONObject(responseBodyStr)
                        val geo = parseProviderResponse(url, json)
                        if (geo != null && geo.latitude != 0.0 && geo.longitude != 0.0) {
                            if (recordGlobalFailure) {
                                synchronized(requestLock) { lastFailureTimestampMs = 0L }
                            }
                            AppLogger.i(TAG, "Successfully resolved Geo-IP via $url: ${geo.city}, ${geo.country} (${geo.ip}) [${geo.latitude}, ${geo.longitude}]")
                            return@withContext geo
                        } else {
                            // Provider returned error payload or incomplete coordinates; try next provider
                            break
                        }
                    }
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Geo-IP lookup unavailable on $url (attempt $attempt): ${e.message}")
                    if (attempt < 2) {
                        delay(400L)
                    }
                }
            }
        }

        if (recordGlobalFailure) {
            synchronized(requestLock) { lastFailureTimestampMs = System.currentTimeMillis() }
            AppLogger.w(TAG, "All HTTPS Geo-IP providers unavailable; skipping exit-node geolocation")
        }
        null
    }

    internal fun parseProviderResponse(url: String, json: JSONObject): GeoLocation? {
        return try {
            when {
                url.contains("ipwho.is") -> {
                    if (json.optBoolean("success", true)) {
                        val connObj = json.optJSONObject("connection")
                        val ispStr = connObj?.optString("isp")?.takeIf { it.isNotBlank() }
                            ?: json.optString("connection", "Unknown ISP")
                        val lat = json.optDouble("latitude", Double.NaN)
                        val lon = json.optDouble("longitude", Double.NaN)
                        if (lat.isNaN() || lon.isNaN()) return null
                        GeoLocation(
                            ip = json.optString("ip", "0.0.0.0"),
                            country = json.optString("country", "Unknown"),
                            countryCode = json.optString("country_code", "UN"),
                            city = json.optString("city", "Unknown"),
                            latitude = lat,
                            longitude = lon,
                            isp = ispStr
                        )
                    } else null
                }
                url.contains("freeipapi.com") -> {
                    val lat = json.optDouble("latitude", Double.NaN)
                    val lon = json.optDouble("longitude", Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) return null
                    GeoLocation(
                        ip = json.optString("ipAddress", "0.0.0.0"),
                        country = json.optString("countryName", "Unknown"),
                        countryCode = json.optString("countryCode", "UN"),
                        city = json.optString("cityName", "Unknown"),
                        latitude = lat,
                        longitude = lon,
                        isp = "Unknown ISP"
                    )
                }
                url.contains("ipapi.co/") -> {
                    if (!json.optBoolean("error", false) && !json.has("error")) {
                        val lat = json.optDouble("latitude", Double.NaN)
                        val lon = json.optDouble("longitude", Double.NaN)
                        if (lat.isNaN() || lon.isNaN()) return null
                        GeoLocation(
                            ip = json.optString("ip", "0.0.0.0"),
                            country = json.optString("country_name", "Unknown"),
                            countryCode = json.optString("country_code", "UN"),
                            city = json.optString("city", "Unknown"),
                            latitude = lat,
                            longitude = lon,
                            isp = json.optString("org", "Unknown ISP")
                        )
                    } else null
                }
                url.contains("ipinfo.io") -> {
                    if (json.has("error")) return null
                    val loc = json.optString("loc", "0.0,0.0")
                    var lat = 0.0
                    var lon = 0.0
                    if (loc.contains(",")) {
                        val parts = loc.split(",")
                        lat = parts[0].trim().toDoubleOrNull() ?: 0.0
                        lon = parts.getOrNull(1)?.trim()?.toDoubleOrNull() ?: 0.0
                    }
                    val countryVal = json.optString("country", "UN")
                    val countryCode = if (countryVal.length == 2) countryVal else "UN"
                    GeoLocation(
                        ip = json.optString("ip", "0.0.0.0"),
                        country = countryVal,
                        countryCode = countryCode,
                        city = json.optString("city", "Unknown"),
                        latitude = lat,
                        longitude = lon,
                        isp = json.optString("org", "Unknown ISP")
                    )
                }
                url.contains("api.ip.sb") -> {
                    val lat = json.optDouble("latitude", Double.NaN)
                    val lon = json.optDouble("longitude", Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) return null
                    GeoLocation(
                        ip = json.optString("ip", "0.0.0.0"),
                        country = json.optString("country", "Unknown"),
                        countryCode = json.optString("country_code", "UN"),
                        city = json.optString("city", "Unknown"),
                        latitude = lat,
                        longitude = lon,
                        isp = json.optString("isp", json.optString("organization", "Unknown ISP"))
                    )
                }
                url.contains("get.geojs.io") -> {
                    val lat = json.optString("latitude").toDoubleOrNull() ?: json.optDouble("latitude", Double.NaN)
                    val lon = json.optString("longitude").toDoubleOrNull() ?: json.optDouble("longitude", Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) return null
                    GeoLocation(
                        ip = json.optString("ip", "0.0.0.0"),
                        country = json.optString("country", "Unknown"),
                        countryCode = json.optString("country_code", "UN"),
                        city = json.optString("city", "Unknown"),
                        latitude = lat,
                        longitude = lon,
                        isp = json.optString("organization_name", json.optString("organization", "Unknown ISP"))
                    )
                }
                else -> null
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed parsing JSON for $url: ${e.message}")
            null
        }
    }

    private data class CountryCentroid(
        val countryName: String,
        val cityName: String,
        val latitude: Double,
        val longitude: Double
    )

    private val COUNTRY_CENTROIDS = mapOf(
        "US" to CountryCentroid("United States", "Ashburn", 39.0438, -77.4874),
        "DE" to CountryCentroid("Germany", "Frankfurt", 50.1109, 8.6821),
        "GB" to CountryCentroid("United Kingdom", "London", 51.5072, -0.1276),
        "UK" to CountryCentroid("United Kingdom", "London", 51.5072, -0.1276),
        "NL" to CountryCentroid("Netherlands", "Amsterdam", 52.3676, 4.9041),
        "FR" to CountryCentroid("France", "Paris", 48.8566, 2.3522),
        "SG" to CountryCentroid("Singapore", "Singapore", 1.3521, 103.8198),
        "JP" to CountryCentroid("Japan", "Tokyo", 35.6762, 139.6503),
        "CA" to CountryCentroid("Canada", "Toronto", 43.6532, -79.3832),
        "AU" to CountryCentroid("Australia", "Sydney", -33.8688, 151.2093),
        "CH" to CountryCentroid("Switzerland", "Zurich", 47.3769, 8.5417),
        "SE" to CountryCentroid("Sweden", "Stockholm", 59.3293, 18.0686),
        "FI" to CountryCentroid("Finland", "Helsinki", 60.1699, 24.9384),
        "AE" to CountryCentroid("United Arab Emirates", "Dubai", 25.2048, 55.2708),
        "TR" to CountryCentroid("Turkey", "Istanbul", 41.0082, 28.9784),
        "IN" to CountryCentroid("India", "Mumbai", 19.0760, 72.8777),
        "KR" to CountryCentroid("South Korea", "Seoul", 37.5665, 126.9780),
        "HK" to CountryCentroid("Hong Kong", "Hong Kong", 22.3193, 114.1694),
        "PL" to CountryCentroid("Poland", "Warsaw", 52.2297, 21.0122),
        "IT" to CountryCentroid("Italy", "Milan", 45.4642, 9.1900),
        "ES" to CountryCentroid("Spain", "Madrid", 40.4168, -3.7038),
        "BR" to CountryCentroid("Brazil", "Sao Paulo", -23.5505, -46.6333),
        "AF" to CountryCentroid("Afghanistan", "Kabul", 34.5553, 69.2075)
    )
}
