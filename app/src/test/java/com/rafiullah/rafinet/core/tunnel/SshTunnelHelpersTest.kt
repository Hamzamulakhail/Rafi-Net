package com.rafiullah.rafinet.core.tunnel

import com.rafiullah.rafinet.core.tunnel.v2ray.TrojanBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SshTunnelHelpersTest {

    @Test
    fun isIpLiteral_detectsIpv4Ipv6AndDomains() {
        assertTrue(SshTunnelHelpers.isIpLiteral("1.2.3.4"))
        assertTrue(SshTunnelHelpers.isIpLiteral("192.168.100.1"))
        assertTrue(SshTunnelHelpers.isIpLiteral("2001:db8::1"))
        assertTrue(SshTunnelHelpers.isIpLiteral("[::1]"))
        assertFalse(SshTunnelHelpers.isIpLiteral("vpn.example.com"))
        assertFalse(SshTunnelHelpers.isIpLiteral("sub.domain-1.org"))
        assertFalse(SshTunnelHelpers.isIpLiteral(""))
    }

    @Test
    fun expandPayload_replacesPlaceholdersAndSplits() {
        val template = "GET / HTTP/1.1[crlf]Host: [sni][crlf][split]CONNECT [host_port] HTTP/1.1[crlf][crlf]"
        val parts = SshTunnelHelpers.expandPayload(
            template = template,
            host = "edge.example.com",
            port = 443,
            sni = "cdn.example.com",
            userAgent = "TestUA"
        )
        assertEquals(2, parts.size)
        assertEquals("GET / HTTP/1.1\r\nHost: cdn.example.com\r\n", parts[0])
        assertEquals("CONNECT edge.example.com:443 HTTP/1.1\r\n\r\n", parts[1])
    }

    @Test
    fun isHttpUpgradeAccepted_handlesStatusesAndSshBanner() {
        assertTrue(SshTunnelHelpers.isHttpUpgradeAccepted("HTTP/1.1 101 Switching Protocols"))
        assertTrue(SshTunnelHelpers.isHttpUpgradeAccepted("HTTP/1.1 200 Connection established"))
        assertTrue(SshTunnelHelpers.isHttpUpgradeAccepted("SSH-2.0-OpenSSH_9.3"))
        assertFalse(SshTunnelHelpers.isHttpUpgradeAccepted("HTTP/1.1 403 Forbidden"))
        assertFalse(SshTunnelHelpers.isHttpUpgradeAccepted("HTTP/1.1 502 Bad Gateway"))
        assertFalse(SshTunnelHelpers.isHttpUpgradeAccepted(""))
    }

    @Test
    fun trojanSha224Hex_returns56LowercaseHexChars() {
        // RFC/NIST known SHA-224("abc") vector
        val hash = TrojanBridge.sha224Hex("abc")
        assertEquals(56, hash.length)
        assertEquals("23097d223405d8228642a477bda255b32aadbce4bda0b3f7e36c9da7", hash)
    }
}
