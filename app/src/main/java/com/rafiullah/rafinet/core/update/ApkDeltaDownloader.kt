package com.rafiullah.rafinet.core.update

import com.rafiullah.rafinet.core.model.AppLogger
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Pure JVM-testable ZIP-span delta updater for Android APKs.
 *
 * How it works:
 * 1. Both CI (Python) and the Android client parse an APK's Central Directory to get sorted
 *    `localHeaderOffset` values, forming contiguous non-overlapping byte spans that cover
 *    every ZIP entry plus the trailing APK Signing Block / Central Directory / EOCD.
 * 2. The client hashes each span in its currently installed APK (`sourceDir`) and matches
 *    them against the new release's `.delta.json` manifest.
 * 3. Unchanged spans (typically 80–95% of the APK: third-party dex files, native libs,
 *    fonts, images) are copied directly from local storage with zero bytes downloaded.
 * 4. Only missing/changed spans are fetched via HTTP `Range: bytes=start-end` requests.
 * 5. The reconstructed APK's full-file SHA-256 is verified byte-for-byte against the
 *    manifest before returning success.
 */
object ApkDeltaDownloader {
    private const val TAG = "ApkDeltaDownloader"
    private const val EOCD_SIGNATURE = 0x06054b50
    private const val CD_HEADER_SIGNATURE = 0x02014b50
    private const val MAX_EOCD_SEARCH = 65536 + 22
    private const val RANGE_MERGE_GAP_BYTES = 2048L
    private const val COPY_BUF_SIZE = 64 * 1024

    data class Span(val offset: Long, val length: Long, val sha256: String)
    data class DeltaManifest(val totalSize: Long, val apkSha256: String, val spans: List<Span>)
    data class ByteRange(val start: Long, val endInclusive: Long) {
        val length: Long get() = endInclusive - start + 1L
    }

    data class DeltaResult(
        val success: Boolean,
        val downloadedBytes: Long = 0L,
        val reusedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val fallbackReason: String? = null
    )

    fun parseManifest(jsonBody: String): DeltaManifest? {
        return try {
            val obj = JSONObject(jsonBody)
            val totalSize = obj.optLong("size", 0L)
            val sha256 = obj.optString("sha256", "").lowercase()
            val arr = obj.optJSONArray("spans") ?: return null
            if (totalSize <= 0L || sha256.length != 64 || arr.length() == 0) return null
            val spans = ArrayList<Span>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: return null
                val o = item.optLong("o", -1L)
                val l = item.optLong("l", -1L)
                val h = item.optString("h", "").lowercase()
                if (o < 0L || l <= 0L || h.length != 64) return null
                spans.add(Span(o, l, h))
            }
            DeltaManifest(totalSize, sha256, spans)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads ZIP Central Directory to compute sorted, contiguous byte spans covering `[0, fileLength)`.
     */
    fun indexApkSpans(apkFile: File): List<Span> {
        RandomAccessFile(apkFile, "r").use { raf ->
            val fileLength = raf.length()
            if (fileLength < 22L) return emptyList()

            val searchLen = minOf(fileLength, MAX_EOCD_SEARCH.toLong()).toInt()
            val tail = ByteArray(searchLen)
            raf.seek(fileLength - searchLen)
            raf.readFully(tail)

            var eocdPos = -1
            for (i in searchLen - 22 downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4b.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    eocdPos = i
                    break
                }
            }
            if (eocdPos < 0) return emptyList()

            val eocdBuf = ByteBuffer.wrap(tail, eocdPos, 22).slice().order(ByteOrder.LITTLE_ENDIAN)
            if (eocdBuf.getInt(0) != EOCD_SIGNATURE) return emptyList()
            val totalEntries = eocdBuf.getShort(10).toInt() and 0xFFFF
            val cdSize = eocdBuf.getInt(12).toLong() and 0xFFFFFFFFL
            val cdOffset = eocdBuf.getInt(16).toLong() and 0xFFFFFFFFL
            if (cdOffset < 0L || cdSize < 0L || cdOffset + cdSize > fileLength) return emptyList()

            val cdBytes = ByteArray(cdSize.toInt())
            raf.seek(cdOffset)
            raf.readFully(cdBytes)
            val cdBuf = ByteBuffer.wrap(cdBytes).order(ByteOrder.LITTLE_ENDIAN)

            val offsets = ArrayList<Long>(totalEntries)
            var p = 0
            while (p + 46 <= cdBytes.size) {
                if (cdBuf.getInt(p) != CD_HEADER_SIGNATURE) break
                val nameLen = cdBuf.getShort(p + 28).toInt() and 0xFFFF
                val extraLen = cdBuf.getShort(p + 30).toInt() and 0xFFFF
                val commentLen = cdBuf.getShort(p + 32).toInt() and 0xFFFF
                val localHeaderOffset = cdBuf.getInt(p + 42).toLong() and 0xFFFFFFFFL
                offsets.add(localHeaderOffset)
                p += 46 + nameLen + extraLen + commentLen
            }

            val sortedOffsets = offsets.filter { it in 0L until fileLength }.distinct().sorted()
            if (sortedOffsets.isEmpty()) return emptyList()

            val spans = ArrayList<Span>(sortedOffsets.size + 2)
            var cursor = 0L
            for (next in sortedOffsets) {
                if (next > cursor) {
                    spans.add(Span(cursor, next - cursor, sha256Slice(raf, cursor, next - cursor)))
                    cursor = next
                }
            }
            if (cursor < fileLength) {
                spans.add(Span(cursor, fileLength - cursor, sha256Slice(raf, cursor, fileLength - cursor)))
            }
            return spans
        }
    }

    /**
     * Merges adjacent or nearly-adjacent missing spans to minimize HTTP Range requests.
     */
    fun mergeRanges(spans: List<Span>, maxGapBytes: Long = RANGE_MERGE_GAP_BYTES): List<ByteRange> {
        if (spans.isEmpty()) return emptyList()
        val sorted = spans.sortedBy { it.offset }
        val merged = mutableListOf<ByteRange>()
        var curStart = sorted[0].offset
        var curEnd = sorted[0].offset + sorted[0].length - 1L
        for (i in 1 until sorted.size) {
            val s = sorted[i]
            val sEnd = s.offset + s.length - 1L
            if (s.offset <= curEnd + 1L + maxGapBytes) {
                if (sEnd > curEnd) curEnd = sEnd
            } else {
                merged.add(ByteRange(curStart, curEnd))
                curStart = s.offset
                curEnd = sEnd
            }
        }
        merged.add(ByteRange(curStart, curEnd))
        return merged
    }

    fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(COPY_BUF_SIZE)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().toHexString()
    }

    private fun sha256Slice(raf: RandomAccessFile, offset: Long, length: Long): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(minOf(COPY_BUF_SIZE.toLong(), length).toInt().coerceAtLeast(1))
        raf.seek(offset)
        var remaining = length
        while (remaining > 0L) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val read = raf.read(buf, 0, toRead)
            if (read <= 0) throw java.io.EOFException("Unexpected EOF hashing APK slice at $offset")
            md.update(buf, 0, read)
            remaining -= read
        }
        return md.digest().toHexString()
    }

    private fun ByteArray.toHexString(): String {
        val chars = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = chars[v ushr 4]
            out[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(out)
    }

    /**
     * Attempts to reconstruct [outputApk] by reusing unchanged spans from [installedApk]
     * and downloading only missing ranges from [apkUrl] using HTTP Range requests.
     */
    fun downloadDelta(
        client: OkHttpClient,
        installedApk: File,
        apkUrl: String,
        manifest: DeltaManifest,
        outputApk: File,
        userAgent: String,
        onProgress: (downloadedBytes: Long, downloadTotalBytes: Long, reusedBytes: Long) -> Unit
    ): DeltaResult {
        if (!installedApk.exists() || !installedApk.canRead()) {
            return DeltaResult(false, fallbackReason = "Installed APK not readable")
        }

        val localSpans = try {
            indexApkSpans(installedApk)
        } catch (e: Exception) {
            return DeltaResult(false, fallbackReason = "Local APK scan failed: ${e.message}")
        }
        if (localSpans.isEmpty()) {
            return DeltaResult(false, fallbackReason = "Local APK has no readable spans")
        }

        val localByHash = HashMap<String, Span>(localSpans.size * 2)
        for (s in localSpans) {
            localByHash.putIfAbsent(s.sha256, s)
        }

        val reused = ArrayList<Pair<Span, Span>>() // (targetSpan, localSpan)
        val missing = ArrayList<Span>()
        var reusedBytes = 0L

        for (target in manifest.spans) {
            val match = localByHash[target.sha256]
            if (match != null && match.length == target.length) {
                reused.add(target to match)
                reusedBytes += target.length
            } else {
                missing.add(target)
            }
        }

        val rangesToDownload = mergeRanges(missing)
        val downloadTotal = rangesToDownload.sumOf { it.length }

        // If delta wouldn't save meaningful data (e.g. >85% changed), let full download handle it
        if (reusedBytes < manifest.totalSize * 0.15 || downloadTotal >= manifest.totalSize) {
            return DeltaResult(false, fallbackReason = "Too many changes for delta update")
        }

        AppLogger.i(
            TAG,
            "Delta plan: reusing ${UpdateVersionHelper.formatMb(reusedBytes)} locally, " +
                "downloading ${UpdateVersionHelper.formatMb(downloadTotal)} in ${rangesToDownload.size} range(s)"
        )

        if (outputApk.exists()) outputApk.delete()

        var downloadedSoFar = 0L
        var lastEmit = 0L
        onProgress(0L, downloadTotal, reusedBytes)

        try {
            RandomAccessFile(outputApk, "rw").use { out ->
                out.setLength(manifest.totalSize)

                // 1. Copy unchanged spans directly from installed APK
                RandomAccessFile(installedApk, "r").use { src ->
                    val buf = ByteArray(COPY_BUF_SIZE)
                    for ((target, local) in reused) {
                        src.seek(local.offset)
                        out.seek(target.offset)
                        var remaining = target.length
                        while (remaining > 0L) {
                            val n = minOf(buf.size.toLong(), remaining).toInt()
                            val read = src.read(buf, 0, n)
                            if (read <= 0) throw java.io.EOFException("Unexpected EOF reading local APK")
                            out.write(buf, 0, read)
                            remaining -= read
                        }
                    }
                }

                // 2. Download ONLY missing byte ranges via HTTP Range requests
                val buf = ByteArray(COPY_BUF_SIZE)
                for (range in rangesToDownload) {
                    val req = Request.Builder()
                        .url(apkUrl)
                        .header("User-Agent", userAgent)
                        .header("Range", "bytes=${range.start}-${range.endInclusive}")
                        .build()

                    client.newCall(req).execute().use { resp ->
                        if (resp.code != 206) {
                            return DeltaResult(
                                false,
                                fallbackReason = "Server returned HTTP ${resp.code} instead of 206 Partial Content"
                            )
                        }
                        val body = resp.body ?: return DeltaResult(false, fallbackReason = "Empty range response")
                        out.seek(range.start)
                        var writtenForRange = 0L
                        body.byteStream().use { input ->
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                writtenForRange += read
                                downloadedSoFar += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 120L || downloadedSoFar >= downloadTotal) {
                                    lastEmit = now
                                    onProgress(downloadedSoFar, downloadTotal, reusedBytes)
                                }
                            }
                        }
                        if (writtenForRange != range.length) {
                            return DeltaResult(false, fallbackReason = "Incomplete range received ($writtenForRange/${range.length})")
                        }
                    }
                }
            }

            // 3. Verify reconstructed APK matches manifest SHA-256 byte-for-byte
            val actualSha = sha256File(outputApk)
            if (!actualSha.equals(manifest.apkSha256, ignoreCase = true)) {
                outputApk.delete()
                return DeltaResult(false, fallbackReason = "Reconstructed APK SHA-256 mismatch")
            }

            AppLogger.i(
                TAG,
                "Delta update verified OK! Downloaded ${UpdateVersionHelper.formatMb(downloadedSoFar)} " +
                    "(saved ${UpdateVersionHelper.formatMb(reusedBytes)})"
            )
            return DeltaResult(
                success = true,
                downloadedBytes = downloadedSoFar,
                reusedBytes = reusedBytes,
                totalBytes = manifest.totalSize
            )
        } catch (e: Exception) {
            runCatching { outputApk.delete() }
            return DeltaResult(false, fallbackReason = "Delta failed: ${e.message}")
        }
    }
}
