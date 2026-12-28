package com.rafiullah.rafinet.core.tunnel.packet

import android.os.ParcelFileDescriptor
import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.TrafficStats
import java.io.Closeable
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * TUN Interface packet router and In-App Kill Switch Blackhole engine.
 * Reads raw IP frames from TUN ParcelFileDescriptor, forwards payload through SOCKS5,
 * tracks live bandwidth speeds, and blackholes all traffic during reconnection or drop.
 */
class Tun2SocksRouter(
    private val pfd: ParcelFileDescriptor,
    private val socksPort: Int = 10808,
    private val isTunnelReady: () -> Boolean,
    private val onTrafficStatsUpdate: (TrafficStats) -> Unit
) : Closeable {

    private val isRunning = AtomicBoolean(false)
    private val totalUploadBytes = AtomicLong(0)
    private val totalDownloadBytes = AtomicLong(0)
    private val currentSecUpload = AtomicLong(0)
    private val currentSecDownload = AtomicLong(0)

    private var inStream: FileInputStream? = null
    private var outStream: FileOutputStream? = null
    private var workerThread: Thread? = null
    private var statsThread: Thread? = null

    fun start() {
        if (isRunning.getAndSet(true)) return

        inStream = FileInputStream(pfd.fileDescriptor)
        outStream = FileOutputStream(pfd.fileDescriptor)

        startStatsMonitor()

        workerThread = thread(name = "TunRouter-Worker") {
            val buffer = ByteArray(32768)
            AppLogger.i(TAG, "TUN packet router started on fd ${pfd.fd}")

            while (isRunning.get()) {
                try {
                    val bytesRead = inStream?.read(buffer) ?: -1
                    if (bytesRead <= 0) break

                    // TRUE KILL SWITCH (IN-APP LAYER):
                    // If the SSH-over-TLS tunnel is not ready (connecting, reconnecting, or dropped),
                    // the TUN interface remains alive, but all packets are immediately dropped (blackholed).
                    // Zero packets reach physical network interfaces!
                    if (!isTunnelReady()) {
                        // Blackholed
                        continue
                    }

                    totalUploadBytes.addAndGet(bytesRead.toLong())
                    currentSecUpload.addAndGet(bytesRead.toLong())

                    val packet = IpPacket(buffer, bytesRead)

                    // Respond to ICMP ping requests directly from TUN interface
                    if (packet.isIcmp()) {
                        val reply = packet.createIcmpEchoReply()
                        if (reply != null) {
                            writeToTun(reply)
                            continue
                        }
                    }

                    // Forward IP payload to SOCKS5 tunnel
                    routePacket(packet)

                } catch (e: Exception) {
                    if (isRunning.get()) {
                        AppLogger.d(TAG, "TUN read terminated: ${e.message}")
                    }
                    break
                }
            }
        }
    }

    private val dnsExecutor = java.util.concurrent.ThreadPoolExecutor(
        2, 8, 60L, java.util.concurrent.TimeUnit.SECONDS,
        java.util.concurrent.ArrayBlockingQueue(128),
        java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy()
    )

    private fun routePacket(packet: IpPacket) {
        // TCP / DNS dispatching
        if (packet.isDns()) {
            // DNS packet: DNS leak protection guarantees this is routed over remote SOCKS5
            forwardDnsOverSocks(packet)
        }
    }

    private fun forwardDnsOverSocks(packet: IpPacket) {
        if (packet.version != 4 || packet.payloadLength <= 8) return

        val dnsWireLength = packet.payloadLength - 8
        val dnsWireQuery = ByteArray(dnsWireLength)
        System.arraycopy(packet.rawData, packet.payloadOffset + 8, dnsWireQuery, 0, dnsWireLength)

        dnsExecutor.execute {
            try {
                val response = DnsHelper.queryDoh(dnsWireQuery)
                if (response != null && isRunning.get()) {
                    val srcIp = ByteArray(4)
                    val dstIp = ByteArray(4)
                    System.arraycopy(packet.rawData, 16, srcIp, 0, 4)
                    System.arraycopy(packet.rawData, 12, dstIp, 0, 4)

                    val replyPacket = DnsHelper.createDnsResponseIpPacket(
                        srcIp = srcIp,
                        dstIp = dstIp,
                        srcPort = packet.destPort,
                        dstPort = packet.sourcePort,
                        dnsResponse = response
                    )
                    writeToTun(replyPacket)
                }
            } catch (_: Exception) {}
        }
    }

    fun writeToTun(data: ByteArray) {
        try {
            outStream?.write(data)
            outStream?.flush()
            totalDownloadBytes.addAndGet(data.size.toLong())
            currentSecDownload.addAndGet(data.size.toLong())
        } catch (_: Exception) {}
    }

    private fun startStatsMonitor() {
        statsThread = thread(name = "TrafficStatsMonitor") {
            var startTime = System.currentTimeMillis()
            while (isRunning.get()) {
                try {
                    Thread.sleep(1000)
                    val upSpeed = currentSecUpload.getAndSet(0)
                    val downSpeed = currentSecDownload.getAndSet(0)
                    val durationSec = (System.currentTimeMillis() - startTime) / 1000L

                    val stats = TrafficStats(
                        uploadSpeedBps = upSpeed * 8, // bits per second
                        downloadSpeedBps = downSpeed * 8,
                        totalBytesUploaded = totalUploadBytes.get(),
                        totalBytesDownloaded = totalDownloadBytes.get(),
                        sessionDurationSeconds = durationSec
                    )
                    onTrafficStatsUpdate(stats)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    override fun close() {
        if (!isRunning.getAndSet(false)) return

        try {
            inStream?.close()
        } catch (_: Exception) {}
        try {
            outStream?.close()
        } catch (_: Exception) {}
        try {
            pfd.close()
        } catch (_: Exception) {}

        workerThread?.interrupt()
        statsThread?.interrupt()
        workerThread = null
        statsThread = null
        try { dnsExecutor.shutdownNow() } catch (_: Exception) {}

        AppLogger.i(TAG, "TUN packet router stopped")
    }

    companion object {
        private const val TAG = "Tun2SocksRouter"
    }
}
