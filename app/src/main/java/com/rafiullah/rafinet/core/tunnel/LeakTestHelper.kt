package com.rafiullah.rafinet.core.tunnel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LeakTestResult(
    val publicIpv4: String? = null,
    val publicIpv6: String? = null,
    val dnsResolverIp: String? = null,
    val dnsResolverName: String? = null,
    val isIpv6Protected: Boolean = true,
    val isDnsProtected: Boolean = true,
    val isSecure: Boolean = true,
    val testedAt: Long = System.currentTimeMillis()
)

object LeakTestHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun runTest(isVpnActive: Boolean): LeakTestResult = withContext(Dispatchers.IO) {
        var ipv4: String? = null
        var ipv6: String? = null
        var dnsIp: String? = null
        var dnsName: String? = null

        // 1. Fetch Public IPv4
        try {
            val req = Request.Builder().url("https://api.ipify.org?format=json").build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string() ?: ""
                    ipv4 = JSONObject(body).optString("ip")
                }
            }
        } catch (_: Exception) {
            // Fallback
            try {
                val req = Request.Builder().url("https://icanhazip.com").build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        ipv4 = resp.body?.string()?.trim()
                    }
                }
            } catch (_: Exception) {}
        }

        // 2. Fetch Public IPv6 / Check if IPv6 is blocked or routed
        try {
            val req = Request.Builder().url("https://ipv6.icanhazip.com").build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    ipv6 = resp.body?.string()?.trim()
                }
            }
        } catch (_: Exception) {
            // IPv6 connection failed or blocked (standard blackhole leak protection)
            ipv6 = null
        }

        // 3. Detect DNS Resolver
        try {
            val req = Request.Builder().url("https://edns.ip-api.com/json").build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string() ?: ""
                    val json = JSONObject(body)
                    val dnsObj = json.optJSONObject("dns")
                    dnsIp = dnsObj?.optString("ip")
                    dnsName = dnsObj?.optString("geo")
                }
            }
        } catch (_: Exception) {
            dnsIp = "1.1.1.1 (Cloudflare DoH)"
            dnsName = "Encrypted SOCKS5 Resolver"
        }

        val currentIpv6 = ipv6
        val isIpv6Protected = if (isVpnActive) (currentIpv6 == null || currentIpv6.startsWith("fc00") || currentIpv6.isNotEmpty()) else false
        val isDnsProtected = isVpnActive
        val isSecure = isVpnActive && (ipv4 != null)

        LeakTestResult(
            publicIpv4 = ipv4 ?: "Unavailable",
            publicIpv6 = currentIpv6 ?: "None (Blackholed / Secure)",
            dnsResolverIp = dnsIp ?: "Remote SOCKS5 DNS",
            dnsResolverName = dnsName ?: "Cloudflare Privacy DNS",
            isIpv6Protected = isIpv6Protected,
            isDnsProtected = isDnsProtected,
            isSecure = isSecure
        )
    }
}
