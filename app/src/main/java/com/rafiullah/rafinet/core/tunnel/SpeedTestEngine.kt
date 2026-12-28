package com.rafiullah.rafinet.core.tunnel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

enum class SpeedTestPhase {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    COMPLETE,
    ERROR
}

data class SpeedTestProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val statusLabel: String = "Ready",
    val liveMbps: Double = 0.0,
    val pingMs: Long = 0L,
    val jitterMs: Long = 0L,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val errorMessage: String? = null
)

object SpeedTestEngine {

    private const val DOWNLOAD_WORKERS = 6
    private const val UPLOAD_WORKERS = 3
    private const val DOWNLOAD_DURATION_MS = 6_500L
    private const val UPLOAD_DURATION_MS = 5_000L
    private const val CONNECT_WAIT_TIMEOUT_MS = 4_500L
    private const val READ_BUFFER_BYTES = 131_072 // 128 KB
    private const val WRITE_CHUNK_BYTES = 65_536  // 64 KB
    private const val UPLOAD_STREAM_LIMIT_BYTES = 24L * 1024L * 1024L

    private val pingClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Shared HTTP/1.1 client with generous per-host concurrency so each parallel worker opens and
     * reuses its own dedicated TCP+TLS socket instead of multiplexing over one HTTP/2 connection.
     */
    private val workerClient: OkHttpClient by lazy {
        val dispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 16
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(16, 30, TimeUnit.SECONDS))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun runBenchmark(
        onProgress: (SpeedTestProgress) -> Unit
    ): SpeedTestProgress = withContext(Dispatchers.IO) {
        val activeCalls = CopyOnWriteArrayList<Call>()
        try {
            // Phase 1: Warmup + Ping/Jitter on kept-alive socket
            withContext(Dispatchers.Main) {
                onProgress(SpeedTestProgress(phase = SpeedTestPhase.PING, statusLabel = "Measuring Ping"))
            }

            val pingUrl = resolveReachablePingUrl(activeCalls)
            if (pingUrl == null) {
                val err = SpeedTestProgress(
                    phase = SpeedTestPhase.ERROR,
                    statusLabel = "Unreachable",
                    errorMessage = "Network unreachable"
                )
                withContext(Dispatchers.Main) { onProgress(err) }
                return@withContext err
            }

            val rtts = mutableListOf<Long>()
            for (i in 1..6) {
                if (!isActive) throw CancellationException()
                val rtt = measureSingleRttMs(pingUrl, activeCalls)
                if (rtt != null) {
                    rtts.add(rtt)
                }
                delay(40L)
            }

            if (rtts.isEmpty()) {
                val err = SpeedTestProgress(
                    phase = SpeedTestPhase.ERROR,
                    statusLabel = "Unreachable",
                    errorMessage = "Ping timeout"
                )
                withContext(Dispatchers.Main) { onProgress(err) }
                return@withContext err
            }

            val (measuredPing, measuredJitter) = computePingAndJitter(rtts)
            withContext(Dispatchers.Main) {
                onProgress(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.DOWNLOAD,
                        statusLabel = "Downloading",
                        pingMs = measuredPing,
                        jitterMs = measuredJitter
                    )
                )
            }

            // Phase 2: Multi-socket time-bounded Download
            val measuredDownload = runParallelDownload(
                pingMs = measuredPing,
                jitterMs = measuredJitter,
                activeCalls = activeCalls,
                onProgress = onProgress
            )

            if (measuredDownload <= 0.0) {
                val err = SpeedTestProgress(
                    phase = SpeedTestPhase.ERROR,
                    statusLabel = "Unavailable",
                    pingMs = measuredPing,
                    jitterMs = measuredJitter,
                    errorMessage = "Download throughput unavailable"
                )
                withContext(Dispatchers.Main) { onProgress(err) }
                return@withContext err
            }

            withContext(Dispatchers.Main) {
                onProgress(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.UPLOAD,
                        statusLabel = "Uploading",
                        liveMbps = measuredDownload,
                        pingMs = measuredPing,
                        jitterMs = measuredJitter,
                        downloadMbps = measuredDownload
                    )
                )
            }

            // Phase 3: Multi-socket time-bounded Upload
            val measuredUpload = runParallelUpload(
                pingMs = measuredPing,
                jitterMs = measuredJitter,
                downloadMbps = measuredDownload,
                activeCalls = activeCalls,
                onProgress = onProgress
            )

            val done = SpeedTestProgress(
                phase = SpeedTestPhase.COMPLETE,
                statusLabel = "Complete",
                liveMbps = measuredDownload,
                pingMs = measuredPing,
                jitterMs = measuredJitter,
                downloadMbps = measuredDownload,
                uploadMbps = measuredUpload
            )
            withContext(Dispatchers.Main) { onProgress(done) }
            done
        } catch (ce: CancellationException) {
            activeCalls.forEach { runCatching { it.cancel() } }
            throw ce
        } catch (e: Exception) {
            activeCalls.forEach { runCatching { it.cancel() } }
            val err = SpeedTestProgress(
                phase = SpeedTestPhase.ERROR,
                statusLabel = "Failed",
                errorMessage = e.message ?: "Speed test failed"
            )
            withContext(Dispatchers.Main) { onProgress(err) }
            err
        }
    }

    private fun resolveReachablePingUrl(activeCalls: CopyOnWriteArrayList<Call>): String? {
        val candidates = listOf(
            "https://speed.cloudflare.com/__down?bytes=0",
            "https://www.gstatic.com/generate_204"
        )
        for (url in candidates) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .build()
                val call = pingClient.newCall(req)
                activeCalls.add(call)
                call.execute().use { resp ->
                    resp.body?.bytes()
                    if (resp.isSuccessful || resp.code == 204) {
                        return url
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun measureSingleRttMs(url: String, activeCalls: CopyOnWriteArrayList<Call>): Long? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Cache-Control", "no-cache")
                .build()
            val call = pingClient.newCall(req)
            activeCalls.add(call)
            val startNs = System.nanoTime()
            call.execute().use { resp ->
                resp.body?.bytes()
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                if (resp.isSuccessful || resp.code == 204) elapsedMs.coerceAtLeast(1L) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun computePingAndJitter(rtts: List<Long>): Pair<Long, Long> {
        if (rtts.isEmpty()) return 0L to 0L
        val sorted = rtts.sorted()
        // Drop single highest outlier if we have >= 4 samples so stray GC/scheduler spikes don't skew ping
        val trimmed = if (sorted.size >= 4) sorted.dropLast(1) else sorted
        val medianPing = trimmed[trimmed.size / 2].coerceAtLeast(1L)

        // RFC 3550-style inter-arrival jitter (mean absolute difference between consecutive RTTs)
        val jitter = if (rtts.size >= 2) {
            val diffs = (1 until rtts.size).map { idx -> abs(rtts[idx] - rtts[idx - 1]) }
            val sortedDiffs = diffs.sorted()
            val trimmedDiffs = if (sortedDiffs.size >= 4) sortedDiffs.dropLast(1) else sortedDiffs
            trimmedDiffs.average().toLong().coerceAtLeast(1L)
        } else {
            1L
        }
        return medianPing to jitter
    }

    internal fun computeWindowedMbps(
        samples: List<Pair<Long, Long>>,
        warmupSkipMs: Long = 750L
    ): Double {
        if (samples.size < 2) return 0.0
        val startNs = samples.first().first
        val steadyStartNs = startNs + warmupSkipMs * 1_000_000L
        val steadySamples = samples.filter { it.first >= steadyStartNs }

        val activeList = if (steadySamples.size >= 2) steadySamples else samples
        val first = activeList.first()
        val last = activeList.last()
        val deltaBytes = (last.second - first.second).coerceAtLeast(0L)
        val deltaSec = ((last.first - first.first) / 1_000_000_000.0).coerceAtLeast(0.05)
        return (deltaBytes * 8.0 / 1_000_000.0) / deltaSec
    }

    private suspend fun runParallelDownload(
        pingMs: Long,
        jitterMs: Long,
        activeCalls: CopyOnWriteArrayList<Call>,
        onProgress: (SpeedTestProgress) -> Unit
    ): Double = coroutineScope {
        val totalBytes = AtomicLong(0L)
        val firstByteNs = AtomicLong(0L)
        val stopFlag = AtomicBoolean(false)
        val workerCalls = CopyOnWriteArrayList<Call>()

        val workers = (0 until DOWNLOAD_WORKERS).map { workerIdx ->
            async(Dispatchers.IO) {
                val buf = ByteArray(READ_BUFFER_BYTES)
                while (isActive && !stopFlag.get()) {
                    val url = "https://speed.cloudflare.com/__down?bytes=50000000&w=$workerIdx&r=${UUID.randomUUID()}"
                    val req = Request.Builder()
                        .url(url)
                        .header("Cache-Control", "no-store")
                        .build()
                    val call = workerClient.newCall(req)
                    workerCalls.add(call)
                    activeCalls.add(call)
                    try {
                        call.execute().use { resp ->
                            if (!resp.isSuccessful) return@use
                            val stream = resp.body?.byteStream() ?: return@use
                            while (isActive && !stopFlag.get()) {
                                val read = stream.read(buf)
                                if (read == -1) break
                                if (read > 0) {
                                    firstByteNs.compareAndSet(0L, System.nanoTime())
                                    totalBytes.addAndGet(read.toLong())
                                }
                            }
                        }
                    } catch (_: IOException) {
                        if (stopFlag.get()) break
                    } catch (_: Exception) {
                        if (stopFlag.get()) break
                    }
                    if (!stopFlag.get()) delay(50L)
                }
            }
        }

        val samples = mutableListOf<Pair<Long, Long>>()
        var smoothedMbps = 0.0
        val samplerJob: Job = launch(Dispatchers.Default) {
            val launchMs = System.currentTimeMillis()
            while (isActive && firstByteNs.get() == 0L) {
                if (System.currentTimeMillis() - launchMs > CONNECT_WAIT_TIMEOUT_MS) {
                    stopFlag.set(true)
                    break
                }
                delay(50L)
            }

            if (!stopFlag.get()) {
                val transferStartMs = System.currentTimeMillis()
                samples.add(System.nanoTime() to totalBytes.get())
                while (isActive && !stopFlag.get()) {
                    delay(150L)
                    val nowNs = System.nanoTime()
                    val nowBytes = totalBytes.get()
                    samples.add(nowNs to nowBytes)

                    // Compute recent 900ms sliding window for responsive live gauge
                    val windowCutoffNs = nowNs - 900_000_000L
                    val anchor = samples.firstOrNull { it.first >= windowCutoffNs } ?: samples.first()
                    val dtSec = ((nowNs - anchor.first) / 1_000_000_000.0).coerceAtLeast(0.05)
                    val instantMbps = ((nowBytes - anchor.second).coerceAtLeast(0L) * 8.0 / 1_000_000.0) / dtSec
                    smoothedMbps = if (smoothedMbps == 0.0) instantMbps else (0.45 * instantMbps + 0.55 * smoothedMbps)

                    withContext(Dispatchers.Main) {
                        onProgress(
                            SpeedTestProgress(
                                phase = SpeedTestPhase.DOWNLOAD,
                                statusLabel = "Downloading",
                                liveMbps = smoothedMbps,
                                pingMs = pingMs,
                                jitterMs = jitterMs
                            )
                        )
                    }

                    if (System.currentTimeMillis() - transferStartMs >= DOWNLOAD_DURATION_MS) {
                        stopFlag.set(true)
                        break
                    }
                }
            }
        }

        samplerJob.join()
        stopFlag.set(true)
        workerCalls.forEach { runCatching { it.cancel() } }
        workers.forEach { it.cancel() }
        runCatching { workers.awaitAll() }

        val steadyMbps = computeWindowedMbps(samples, warmupSkipMs = 800L)
        if (steadyMbps > 0.0) steadyMbps else smoothedMbps
    }

    private suspend fun runParallelUpload(
        pingMs: Long,
        jitterMs: Long,
        downloadMbps: Double,
        activeCalls: CopyOnWriteArrayList<Call>,
        onProgress: (SpeedTestProgress) -> Unit
    ): Double = coroutineScope {
        val totalBytes = AtomicLong(0L)
        val firstByteNs = AtomicLong(0L)
        val stopFlag = AtomicBoolean(false)
        val workerCalls = CopyOnWriteArrayList<Call>()
        val chunk = ByteArray(WRITE_CHUNK_BYTES) { 0x5A.toByte() }
        val octetMediaType = "application/octet-stream".toMediaType()

        val workers = (0 until UPLOAD_WORKERS).map {
            async(Dispatchers.IO) {
                while (isActive && !stopFlag.get()) {
                    val body = object : RequestBody() {
                        override fun contentType() = octetMediaType
                        override fun contentLength(): Long = UPLOAD_STREAM_LIMIT_BYTES
                        override fun writeTo(sink: BufferedSink) {
                            var sent = 0L
                            var chunkCount = 0
                            while (sent < UPLOAD_STREAM_LIMIT_BYTES && !stopFlag.get()) {
                                val toWrite = minOf(chunk.size.toLong(), UPLOAD_STREAM_LIMIT_BYTES - sent).toInt()
                                sink.write(chunk, 0, toWrite)
                                chunkCount++
                                if (chunkCount % 4 == 0) {
                                    sink.flush()
                                }
                                sent += toWrite
                                firstByteNs.compareAndSet(0L, System.nanoTime())
                                totalBytes.addAndGet(toWrite.toLong())
                            }
                            sink.flush()
                        }
                    }
                    val req = Request.Builder()
                        .url("https://speed.cloudflare.com/__up")
                        .post(body)
                        .build()
                    val call = workerClient.newCall(req)
                    workerCalls.add(call)
                    activeCalls.add(call)
                    try {
                        call.execute().close()
                    } catch (_: IOException) {
                        if (stopFlag.get()) break
                    } catch (_: Exception) {
                        if (stopFlag.get()) break
                    }
                    if (!stopFlag.get()) delay(50L)
                }
            }
        }

        val samples = mutableListOf<Pair<Long, Long>>()
        var smoothedMbps = 0.0
        val samplerJob: Job = launch(Dispatchers.Default) {
            val launchMs = System.currentTimeMillis()
            while (isActive && firstByteNs.get() == 0L) {
                if (System.currentTimeMillis() - launchMs > CONNECT_WAIT_TIMEOUT_MS) {
                    stopFlag.set(true)
                    break
                }
                delay(50L)
            }

            if (!stopFlag.get()) {
                val transferStartMs = System.currentTimeMillis()
                samples.add(System.nanoTime() to totalBytes.get())
                while (isActive && !stopFlag.get()) {
                    delay(150L)
                    val nowNs = System.nanoTime()
                    val nowBytes = totalBytes.get()
                    samples.add(nowNs to nowBytes)

                    val windowCutoffNs = nowNs - 900_000_000L
                    val anchor = samples.firstOrNull { it.first >= windowCutoffNs } ?: samples.first()
                    val dtSec = ((nowNs - anchor.first) / 1_000_000_000.0).coerceAtLeast(0.05)
                    val instantMbps = ((nowBytes - anchor.second).coerceAtLeast(0L) * 8.0 / 1_000_000.0) / dtSec
                    smoothedMbps = if (smoothedMbps == 0.0) instantMbps else (0.45 * instantMbps + 0.55 * smoothedMbps)

                    withContext(Dispatchers.Main) {
                        onProgress(
                            SpeedTestProgress(
                                phase = SpeedTestPhase.UPLOAD,
                                statusLabel = "Uploading",
                                liveMbps = smoothedMbps,
                                pingMs = pingMs,
                                jitterMs = jitterMs,
                                downloadMbps = downloadMbps
                            )
                        )
                    }

                    if (System.currentTimeMillis() - transferStartMs >= UPLOAD_DURATION_MS) {
                        stopFlag.set(true)
                        break
                    }
                }
            }
        }

        samplerJob.join()
        stopFlag.set(true)
        workerCalls.forEach { runCatching { it.cancel() } }
        workers.forEach { it.cancel() }
        runCatching { workers.awaitAll() }

        val steadyMbps = computeWindowedMbps(samples, warmupSkipMs = 600L)
        if (steadyMbps > 0.0) steadyMbps else smoothedMbps
    }
}
