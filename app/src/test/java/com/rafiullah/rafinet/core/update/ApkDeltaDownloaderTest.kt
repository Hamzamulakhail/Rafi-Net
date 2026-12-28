package com.rafiullah.rafinet.core.update

import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.net.ServerSocket
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ApkDeltaDownloaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun mergeRanges_coalescesAdjacentAndNearbySpans() {
        val spans = listOf(
            ApkDeltaDownloader.Span(0, 100, "a".repeat(64)),
            ApkDeltaDownloader.Span(100, 50, "b".repeat(64)),
            ApkDeltaDownloader.Span(500, 200, "c".repeat(64)),
            ApkDeltaDownloader.Span(10_000, 500, "d".repeat(64))
        )
        val merged = ApkDeltaDownloader.mergeRanges(spans, maxGapBytes = 1024L)
        assertEquals(2, merged.size)
        assertEquals(ApkDeltaDownloader.ByteRange(0L, 699L), merged[0])
        assertEquals(ApkDeltaDownloader.ByteRange(10_000L, 10_499L), merged[1])
    }

    @Test
    fun parseLatestReleaseJson_extractsApkAndDeltaManifestUrls() {
        val json = """
            {
              "tag_name": "v1.0.9",
              "body": "Bug fixes",
              "assets": [
                {
                  "name": "RafiNet-v1.0.9.apk",
                  "size": 31000000,
                  "browser_download_url": "https://example.com/RafiNet-v1.0.9.apk"
                },
                {
                  "name": "RafiNet-v1.0.9.delta.json",
                  "size": 45000,
                  "browser_download_url": "https://example.com/RafiNet-v1.0.9.delta.json"
                }
              ]
            }
        """.trimIndent()
        val info = UpdateVersionHelper.parseLatestReleaseJson(json)
        assertNotNull(info)
        assertEquals("https://example.com/RafiNet-v1.0.9.apk", info!!.apkDownloadUrl)
        assertEquals("https://example.com/RafiNet-v1.0.9.delta.json", info.deltaManifestUrl)
    }

    @Test
    fun downloadDelta_reusesUnchangedZipEntriesAndMatchesExactSha256() {
        // Build two realistic ZIPs sharing a large 256KB payload with only a tiny code file changed
        val largeUnchanged = ByteArray(256 * 1024) { i -> ((i * 31 + 7) % 251).toByte() }
        val oldApk = tempFolder.newFile("old.apk")
        val newApk = tempFolder.newFile("new.apk")
        val outApk = tempFolder.newFile("reconstructed.apk")

        createTestZip(oldApk, largeUnchanged, "old-app-code-v1".toByteArray())
        createTestZip(newApk, largeUnchanged, "new-app-code-v2-updated".toByteArray())

        val newSpans = ApkDeltaDownloader.indexApkSpans(newApk)
        assertTrue(newSpans.isNotEmpty())
        val newFullSha = ApkDeltaDownloader.sha256File(newApk)

        val manifestJson = JSONObject().apply {
            put("size", newApk.length())
            put("sha256", newFullSha)
            put("spans", JSONArray().apply {
                newSpans.forEach { s ->
                    put(JSONObject().apply {
                        put("o", s.offset)
                        put("l", s.length)
                        put("h", s.sha256)
                    })
                }
            })
        }.toString()
        val manifest = ApkDeltaDownloader.parseManifest(manifestJson)!!
        val newBytes = newApk.readBytes()

        // Serve HTTP 206 Partial Content byte ranges over loopback
        val server = ServerSocket(0)
        val serverThread = thread(isDaemon = true) {
            while (!server.isClosed) {
                val sock = try { server.accept() } catch (_: Exception) { break }
                sock.use { s ->
                    val reader = s.getInputStream().bufferedReader()
                    val reqLine = reader.readLine() ?: return@use
                    var rangeHeader: String? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Range:", ignoreCase = true)) {
                            rangeHeader = line.substringAfter(":").trim()
                        }
                    }
                    val out = s.getOutputStream()
                    if (reqLine.startsWith("GET ") && rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                        val (startStr, endStr) = rangeHeader.removePrefix("bytes=").split("-")
                        val start = startStr.toInt()
                        val end = endStr.toInt().coerceAtMost(newBytes.lastIndex)
                        val len = end - start + 1
                        val headers = "HTTP/1.1 206 Partial Content\r\n" +
                            "Content-Length: $len\r\n" +
                            "Content-Range: bytes $start-$end/${newBytes.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        out.write(headers.toByteArray())
                        out.write(newBytes, start, len)
                        out.flush()
                    } else {
                        out.write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n".toByteArray())
                        out.flush()
                    }
                }
            }
        }

        try {
            val url = "http://127.0.0.1:${server.localPort}/RafiNet-v2.apk"
            val result = ApkDeltaDownloader.downloadDelta(
                client = OkHttpClient(),
                installedApk = oldApk,
                apkUrl = url,
                manifest = manifest,
                outputApk = outApk,
                userAgent = "RafiNet-Test",
                onProgress = { _, _, _ -> }
            )
            assertTrue("Expected delta success, got: ${result.fallbackReason}", result.success)
            assertTrue("Expected >90% reused bytes, got reused=${result.reusedBytes}/${result.totalBytes}", result.reusedBytes > result.totalBytes * 0.9)
            assertTrue("Expected tiny download, got downloaded=${result.downloadedBytes}", result.downloadedBytes < 2048)
            assertEquals(newFullSha, ApkDeltaDownloader.sha256File(outApk))
        } finally {
            server.close()
            serverThread.join(1000)
        }
    }

    private fun createTestZip(file: File, largeUnchanged: ByteArray, appCode: ByteArray) {
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            // Fixed timestamp so unchanged ZIP entry header + payload are identical byte-for-byte
            val bigEntry = ZipEntry("lib/arm64-v8a/libwg-go.so").apply {
                time = 347155200000L
                method = ZipEntry.STORED
                size = largeUnchanged.size.toLong()
                compressedSize = largeUnchanged.size.toLong()
                val crc = java.util.zip.CRC32().apply { update(largeUnchanged) }
                this.crc = crc.value
            }
            zos.putNextEntry(bigEntry)
            zos.write(largeUnchanged)
            zos.closeEntry()

            zos.setLevel(Deflater.DEFAULT_COMPRESSION)
            val codeEntry = ZipEntry("classes15.dex").apply {
                time = 347155200000L
            }
            zos.putNextEntry(codeEntry)
            zos.write(appCode)
            zos.closeEntry()
        }
    }
}
