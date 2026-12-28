package com.rafiullah.rafinet.core.tunnel.packet

import com.rafiullah.rafinet.core.model.AppLogger
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * DNS-over-HTTPS (DoH) Resolver for in-tunnel DNS interception.
 * Completely eliminates DNS leaks by converting raw UDP/53 DNS packets into
 * encrypted RFC 8484 DNS-over-HTTPS wire-format queries.
 */
object DnsHelper {
    private const val TAG = "DnsHelper"
    private val DNS_MESSAGE_MEDIA_TYPE = "application/dns-message".toMediaType()

    private val dohClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    /**
     * Resolves a raw DNS query via DoH (Cloudflare 1.1.1.1 or Google 8.8.8.8)
     */
    fun queryDoh(dnsPayload: ByteArray, dohUrl: String = "https://1.1.1.1/dns-query"): ByteArray? {
        return try {
            val body = dnsPayload.toRequestBody(DNS_MESSAGE_MEDIA_TYPE)
            val request = Request.Builder()
                .url(dohUrl)
                .post(body)
                .header("Accept", "application/dns-message")
                .build()

            dohClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    response.body?.bytes()
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            AppLogger.d(TAG, "DoH resolution failed: ${e.message}")
            null
        }
    }

    /**
     * Wraps a raw DNS wire-format response into an IPv4 UDP packet.
     */
    fun createDnsResponseIpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        dnsResponse: ByteArray
    ): ByteArray {
        val totalLength = 20 + 8 + dnsResponse.size
        val packet = ByteArray(totalLength)

        // IPv4 Header (20 bytes)
        packet[0] = 0x45.toByte() // IPv4, IHL = 5 (20 bytes)
        packet[1] = 0x00.toByte()
        packet[2] = (totalLength shr 8).toByte()
        packet[3] = (totalLength and 0xFF).toByte()
        packet[4] = 0x00.toByte()
        packet[5] = 0x01.toByte() // Identification
        packet[6] = 0x40.toByte() // Don't fragment
        packet[7] = 0x00.toByte()
        packet[8] = 64.toByte()   // TTL = 64
        packet[9] = 17.toByte()   // UDP protocol = 17

        // Source IP (e.g. 1.1.1.1)
        System.arraycopy(srcIp, 0, packet, 12, 4)
        // Dest IP (e.g. 10.0.0.2)
        System.arraycopy(dstIp, 0, packet, 16, 4)

        // IP Header Checksum
        val ipChecksum = computeChecksum(packet, 0, 20)
        packet[10] = (ipChecksum shr 8).toByte()
        packet[11] = (ipChecksum and 0xFF).toByte()

        // UDP Header (8 bytes) at offset 20
        packet[20] = (srcPort shr 8).toByte()
        packet[21] = (srcPort and 0xFF).toByte()
        packet[22] = (dstPort shr 8).toByte()
        packet[23] = (dstPort and 0xFF).toByte()

        val udpLength = 8 + dnsResponse.size
        packet[24] = (udpLength shr 8).toByte()
        packet[25] = (udpLength and 0xFF).toByte()
        packet[26] = 0.toByte() // Optional UDP checksum
        packet[27] = 0.toByte()

        // Payload
        System.arraycopy(dnsResponse, 0, packet, 28, dnsResponse.size)

        return packet
    }

    private fun computeChecksum(data: ByteArray, offset: Int, len: Int): Int {
        var sum = 0
        var i = offset
        var remaining = len
        while (remaining > 1) {
            sum += ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            i += 2
            remaining -= 2
        }
        if (remaining > 0) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while (sum shr 16 != 0) {
            sum = (sum and 0xFFFF) + (sum shr 16)
        }
        return sum.inv() and 0xFFFF
    }
}
