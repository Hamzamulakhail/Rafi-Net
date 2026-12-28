package com.rafiullah.rafinet.core.tunnel.packet

import java.nio.ByteBuffer

/**
 * Lightweight raw IP packet parser for IPv4 and IPv6 headers.
 */
class IpPacket(val rawData: ByteArray, val length: Int) {
    val version: Int = if (length > 0) (rawData[0].toInt() shr 4) and 0x0F else 0
    var protocol: Int = 0
        private set
    var sourcePort: Int = 0
        private set
    var destPort: Int = 0
        private set
    var payloadOffset: Int = 0
        private set
    var payloadLength: Int = 0
        private set

    init {
        parse()
    }

    private fun parse() {
        if (version == 4 && length >= 20) {
            val ihl = (rawData[0].toInt() and 0x0F) * 4
            protocol = rawData[9].toInt() and 0xFF
            payloadOffset = ihl
            payloadLength = (length - ihl).coerceAtLeast(0)

            if (length >= ihl + 4 && (protocol == PROTOCOL_TCP || protocol == PROTOCOL_UDP)) {
                sourcePort = ((rawData[ihl].toInt() and 0xFF) shl 8) or (rawData[ihl + 1].toInt() and 0xFF)
                destPort = ((rawData[ihl + 2].toInt() and 0xFF) shl 8) or (rawData[ihl + 3].toInt() and 0xFF)
            }
        } else if (version == 6 && length >= 40) {
            protocol = rawData[6].toInt() and 0xFF
            payloadOffset = 40
            payloadLength = (length - 40).coerceAtLeast(0)

            if (length >= 44 && (protocol == PROTOCOL_TCP || protocol == PROTOCOL_UDP)) {
                sourcePort = ((rawData[40].toInt() and 0xFF) shl 8) or (rawData[41].toInt() and 0xFF)
                destPort = ((rawData[42].toInt() and 0xFF) shl 8) or (rawData[43].toInt() and 0xFF)
            }
        }
    }

    fun isDns(): Boolean = destPort == 53 || sourcePort == 53
    fun isIcmp(): Boolean = version == 4 && protocol == PROTOCOL_ICMP

    /**
     * If packet is an ICMP Echo Request, constructs an Echo Reply in-place or returns null.
     */
    fun createIcmpEchoReply(): ByteArray? {
        if (!isIcmp() || payloadLength < 8) return null
        val type = rawData[payloadOffset].toInt() and 0xFF
        if (type != 8) return null // Only Echo Request (type 8)

        val reply = rawData.copyOf(length)
        // Swap Source IP and Destination IP
        for (i in 0 until 4) {
            val tmp = reply[12 + i]
            reply[12 + i] = reply[16 + i]
            reply[16 + i] = tmp
        }

        // Change type to 0 (Echo Reply)
        reply[payloadOffset] = 0.toByte()

        // Recompute ICMP checksum
        reply[payloadOffset + 2] = 0
        reply[payloadOffset + 3] = 0
        val icmpChecksum = computeChecksum(reply, payloadOffset, payloadLength)
        reply[payloadOffset + 2] = (icmpChecksum shr 8).toByte()
        reply[payloadOffset + 3] = (icmpChecksum and 0xFF).toByte()

        // Recompute IP checksum
        reply[10] = 0
        reply[11] = 0
        val ipChecksum = computeChecksum(reply, 0, (reply[0].toInt() and 0x0F) * 4)
        reply[10] = (ipChecksum shr 8).toByte()
        reply[11] = (ipChecksum and 0xFF).toByte()

        return reply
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

    companion object {
        const val PROTOCOL_ICMP = 1
        const val PROTOCOL_TCP = 6
        const val PROTOCOL_UDP = 17
    }
}
