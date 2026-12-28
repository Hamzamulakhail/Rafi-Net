package com.rafiullah.rafinet.core.tunnel

import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.security.QrCodeHelper
import com.rafiullah.rafinet.core.tunnel.v2ray.V2RayConfigGenerator
import com.rafiullah.rafinet.core.update.UpdateVersionHelper
import com.rafiullah.rafinet.data.remote.RemoteFeedParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class V2RayAndRemoteSyncTest {

    @Test
    fun parseVmessUri_extractsFieldsAndGeneratesValidConfig() {
        val vmessJson = JSONObject().apply {
            put("v", "2")
            put("ps", "Germany VMess")
            put("add", "de.example.com")
            put("port", "443")
            put("id", "11111111-2222-3333-4444-555555555555")
            put("aid", "0")
            put("net", "ws")
            put("host", "cdn.example.com")
            put("path", "/ray")
            put("tls", "tls")
            put("sni", "cdn.example.com")
        }.toString()
        val uri = "vmess://" + Base64.getEncoder().withoutPadding().encodeToString(vmessJson.toByteArray())

        val profile = QrCodeHelper.parseUriToProfile(uri)
        assertNotNull(profile)
        assertEquals(TunnelProtocol.V2RAY, profile!!.protocol)
        assertEquals("VMESS", profile.v2rayType)
        assertEquals("de.example.com", profile.host)
        assertEquals(443, profile.port)
        assertEquals("ws", profile.v2rayNetwork)
        assertEquals("/ray", profile.v2rayWsPath)
        assertTrue(profile.v2rayTls)

        val config = JSONObject(V2RayConfigGenerator.generateClientConfig(profile, socksPort = 10808))
        assertEquals(10808, config.getJSONArray("inbounds").getJSONObject(0).getInt("port"))
        assertEquals("vmess", config.getJSONArray("outbounds").getJSONObject(0).getString("protocol"))
    }

    @Test
    fun parseVlessRealityUri_preservesRealityFields() {
        val uri = "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@us.example.com:443" +
            "?encryption=none&security=reality&sni=www.microsoft.com&fp=chrome" +
            "&pbk=REALITY_PUB_KEY&sid=abcd1234&flow=xtls-rprx-vision&type=tcp#US%20Reality"
        val profile = QrCodeHelper.parseUriToProfile(uri)
        assertNotNull(profile)
        assertEquals("VLESS", profile!!.v2rayType)
        assertTrue(profile.v2rayReality)
        assertEquals("REALITY_PUB_KEY", profile.v2rayPublicKey)
        assertEquals("abcd1234", profile.v2rayShortId)
        assertEquals("xtls-rprx-vision", profile.v2rayFlow)
        assertEquals("www.microsoft.com", profile.sni)
    }

    @Test
    fun parseTrojanAndShadowsocksUris_workProperly() {
        val trojan = QrCodeHelper.parseUriToProfile("trojan://secretPass@tr.example.com:443?sni=tr.example.com#Trojan%20Node")
        assertNotNull(trojan)
        assertEquals("TROJAN", trojan!!.v2rayType)
        assertEquals("secretPass", trojan.v2rayUuid)
        assertEquals("tr.example.com", trojan.sni)

        val creds = Base64.getEncoder().withoutPadding().encodeToString("aes-256-gcm:myPass123".toByteArray())
        val ss = QrCodeHelper.parseUriToProfile("ss://$creds@ss.example.com:8388#SS%20Server")
        assertNotNull(ss)
        assertEquals("SHADOWSOCKS", ss!!.v2rayType)
        assertEquals("aes-256-gcm", ss.v2rayMethod)
        assertEquals("myPass123", ss.v2rayUuid)
        assertEquals(8388, ss.port)
    }

    @Test
    fun remoteFeedParser_supportsObjectAndArrayWithOfficialPrefix() {
        val objFeed = """
            {
              "version": 2,
              "announcement": "New nodes online",
              "minVersionCode": 5,
              "servers": [
                { "id": "eu1", "name": "Frankfurt", "host": "fr.example.com", "port": 443, "protocol": "SSH_TLS" }
              ]
            }
        """.trimIndent()
        val parsedObj = RemoteFeedParser.parseServersFeed(objFeed)
        assertEquals(2, parsedObj.version)
        assertEquals("New nodes online", parsedObj.announcement)
        assertEquals(5, parsedObj.minVersionCode)
        assertEquals(1, parsedObj.profiles.size)
        assertTrue(parsedObj.profiles[0].isOfficial)
        assertTrue(parsedObj.profiles[0].id.startsWith("official_"))

        val arrayFeed = """
            [
              { "id": "official_us1", "name": "New York", "host": "ny.example.com", "port": 51820, "protocol": "WIREGUARD" }
            ]
        """.trimIndent()
        val parsedArr = RemoteFeedParser.parseServersFeed(arrayFeed)
        assertEquals(1, parsedArr.profiles.size)
        assertEquals("official_us1", parsedArr.profiles[0].id)
        assertTrue(parsedArr.profiles[0].isOfficial)
    }

    @Test
    fun updateVersionHelper_comparesVersionsAndParsesRelease() {
        assertTrue(UpdateVersionHelper.isNewerVersion("v1.0.2", "1.0.1"))
        assertTrue(UpdateVersionHelper.isNewerVersion("v2.0", "1.9.9"))
        assertFalse(UpdateVersionHelper.isNewerVersion("v1.0.1", "1.0.1"))
        assertFalse(UpdateVersionHelper.isNewerVersion("v1.0.0", "1.0.1"))

        val json = """
            {
              "tag_name": "v1.2.0",
              "body": "Bug fixes",
              "assets": [
                {
                  "name": "rafinet-v1.2.0.apk",
                  "browser_download_url": "https://example.com/rafinet-v1.2.0.apk",
                  "size": 10485760
                }
              ]
            }
        """.trimIndent()
        val release = UpdateVersionHelper.parseLatestReleaseJson(json)
        assertNotNull(release)
        assertEquals("1.2.0", release!!.versionName)
        assertEquals("10.0 MB", UpdateVersionHelper.formatMb(release.apkSizeBytes))
    }
}
