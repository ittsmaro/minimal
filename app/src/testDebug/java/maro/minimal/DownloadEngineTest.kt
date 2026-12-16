package maro.minimal

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import maro.minimal.downloads.Downloads
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * The download engine against a real socket, on the JVM.
 *
 * The server here is deliberately dumb: it answers with byte ranges when asked and can be
 * told to ignore them, which is the behaviour that decides whether a file is fetched in
 * four parallel ranges or one stream. Every assertion compares the bytes that landed on
 * disk with the bytes the server served.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DownloadEngineTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private fun payload(bytes: Int): ByteArray = ByteArray(bytes) { (it % 251).toByte() }

    private fun waitFor(id: String, timeoutMs: Long = 40000): Downloads.Item {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val item = Downloads.items.firstOrNull { it.id == id }
            if (item != null && (item.status == Downloads.Status.Done || item.status == Downloads.Status.Failed)) {
                return item
            }
            Thread.sleep(40)
        }
        val item = Downloads.items.firstOrNull { it.id == id }
        fail("download did not finish: " + item)
        error("unreachable")
    }

    @Test
    fun splitsIntoParallelRangesAndLandsByteExact() {
        Downloads.init(app)
        val body = payload(3 * 1024 * 1024)
        RangeServer(body, supportsRange = true).use { server ->
            val id = Downloads.enqueue(
                context = app,
                url = "http://127.0.0.1:" + server.port + "/file.bin",
                name = null,
                mime = "application/octet-stream",
                disposition = null,
                length = body.size.toLong(),
            )
            val item = waitFor(id)
            assertEquals(item.error, Downloads.Status.Done, item.status)
            assertTrue("expected a split download, got " + item.parts.size + " part(s)", item.parts.size >= 2)
            assertNotNull(item.path)
            assertArrayEquals(body, File(item.path!!).readBytes())
            assertEquals(body.size.toLong(), item.done)
        }
    }

    @Test
    fun fallsBackToASingleStreamWhenTheServerIgnoresRanges() {
        Downloads.init(app)
        val body = payload(2 * 1024 * 1024)
        RangeServer(body, supportsRange = false).use { server ->
            val id = Downloads.enqueue(
                context = app,
                url = "http://127.0.0.1:" + server.port + "/plain.bin",
                name = null,
                mime = "application/octet-stream",
                disposition = null,
                length = -1,
            )
            val item = waitFor(id)
            assertEquals(item.error, Downloads.Status.Done, item.status)
            assertEquals(1, item.parts.size)
            assertArrayEquals(body, File(item.path!!).readBytes())
        }
    }

    @Test
    fun pauseKeepsWhatItHasAndResumeFinishesTheFile() {
        Downloads.init(app)
        val body = payload(4 * 1024 * 1024)
        RangeServer(body, supportsRange = true, chunkDelayMs = 8).use { server ->
            val id = Downloads.enqueue(
                context = app,
                url = "http://127.0.0.1:" + server.port + "/slow.bin",
                name = null,
                mime = "application/octet-stream",
                disposition = null,
                length = body.size.toLong(),
            )
            Thread.sleep(200)
            Downloads.pause(id)
            var paused = false
            val pauseDeadline = System.currentTimeMillis() + 5000
            while (System.currentTimeMillis() < pauseDeadline) {
                val item = Downloads.items.first { it.id == id }
                if (item.status == Downloads.Status.Paused) {
                    paused = true
                    break
                }
                Thread.sleep(40)
            }
            assertTrue("pause did not take effect", paused)
            val partial = Downloads.items.first { it.id == id }
            assertTrue("pause kept nothing", partial.done > 0)

            Downloads.resume(id)
            val item = waitFor(id)
            assertEquals(item.error, Downloads.Status.Done, item.status)
            assertArrayEquals(body, File(item.path!!).readBytes())
        }
    }

    @Test
    fun namesComeFromTheHeaderThenTheUrl() {
        assertEquals(
            "report final.pdf",
            Downloads.nameFor(
                "https://example.com/get?id=9",
                "attachment; filename=\"report final.pdf\"",
                "application/pdf",
            ),
        )
        assertEquals(
            "صورة.png",
            Downloads.nameFor(
                "https://example.com/x",
                "attachment; filename*=UTF-8''%D8%B5%D9%88%D8%B1%D8%A9.png",
                "image/png",
            ),
        )
        assertEquals(
            "clip.mp4",
            Downloads.nameFor("https://cdn.example.com/media/clip.mp4?token=abc", null, "video/mp4"),
        )
        assertEquals(
            "file.pdf",
            Downloads.nameFor("https://example.com/download/file", null, "application/pdf"),
        )
        assertEquals("application/pdf", Downloads.normalizeMime("application/octet-stream", null, "https://x/a.pdf"))
        assertEquals("image/jpeg", Downloads.normalizeMime(null, "a.JPEG", "https://x/a"))
    }

    /** A minimal HTTP server: byte ranges when asked, and optionally not when asked. */
    private class RangeServer(
        private val body: ByteArray,
        private val supportsRange: Boolean,
        private val chunkDelayMs: Long = 0,
    ) : Closeable {

        private val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        val port: Int get() = socket.localPort

        init {
            Thread {
                while (!socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (e: Exception) {
                        return@Thread
                    }
                    Thread { serve(client) }.apply { isDaemon = true }.start()
                }
            }.apply { isDaemon = true }.start()
        }

        private fun serve(client: Socket) {
            client.use { open ->
                val input = open.getInputStream().bufferedReader()
                input.readLine() ?: return
                var range: String? = null
                while (true) {
                    val line = input.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.lowercase().startsWith("range:")) range = line.substringAfter(':').trim()
                }
                var start = 0
                var end = body.size - 1
                var status = "200 OK"
                if (supportsRange && range != null) {
                    val spec = range.removePrefix("bytes=")
                    start = spec.substringBefore('-').trim().toIntOrNull() ?: 0
                    end = spec.substringAfter('-').trim().toIntOrNull() ?: end
                    if (start > body.size - 1) {
                        val header = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        open.getOutputStream().apply { write(header.toByteArray()); flush() }
                        return
                    }
                    end = minOf(end, body.size - 1)
                    status = "206 Partial Content"
                }
                val slice = body.copyOfRange(start, end + 1)
                val head = StringBuilder()
                    .append("HTTP/1.1 ").append(status).append("\r\n")
                    .append("Content-Type: application/octet-stream\r\n")
                    .append("Content-Length: ").append(slice.size).append("\r\n")
                    .append(if (supportsRange) "Accept-Ranges: bytes\r\n" else "")
                    .append(if (status.startsWith("206")) "Content-Range: bytes " + start + "-" + end + "/" + body.size + "\r\n" else "")
                    .append("Connection: close\r\n\r\n")
                    .toString()
                val out = open.getOutputStream()
                out.write(head.toByteArray())
                out.flush()
                var offset = 0
                while (offset < slice.size) {
                    val n = minOf(32 * 1024, slice.size - offset)
                    out.write(slice, offset, n)
                    out.flush()
                    offset += n
                    if (chunkDelayMs > 0) Thread.sleep(chunkDelayMs)
                }
            }
        }

        override fun close() {
            runCatching { socket.close() }
        }
    }
}
