package np.bajra.patro.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class FetcherTest {
    private val requests = CopyOnWriteArrayList<String>()
    private var server: ServerSocket? = null

    @After fun stop() { server?.close() }

    /** Minimal one-request-per-connection HTTP server; returns its base URL. */
    private fun serve(reply: (request: String, s: Socket) -> Unit): String {
        val ss = ServerSocket(0, 10, InetAddress.getLoopbackAddress()).also { server = it }
        thread(isDaemon = true) {
            while (true) {
                val s = try { ss.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val r = s.getInputStream().bufferedReader()
                        val head = generateSequence { r.readLine() }.takeWhile { it.isNotEmpty() }.joinToString("\n")
                        requests += head
                        reply(head, s)
                    } catch (e: Exception) { /* client went away */ } finally { s.close() }
                }
            }
        }
        return "http://127.0.0.1:${ss.localPort}/x.json"
    }

    private fun Socket.send(status: String, headers: String = "", body: String = "") {
        val b = body.toByteArray()
        getOutputStream().apply { write("HTTP/1.1 $status\r\nContent-Length: ${b.size}\r\nConnection: close\r\n$headers\r\n".toByteArray()); write(b); flush() }
    }

    private fun fails(expect: String, block: () -> Unit) {
        try { block() } catch (e: DataException) {
            assertTrue("'${e.message}' should mention '$expect'", e.message!!.contains(expect, true)); return
        }
        fail("expected failure: $expect")
    }

    @Test fun onlyHttps() {
        assertEquals("https://example.org/a.json", Fetcher.checkUrl(" https://example.org/a.json "))
        fails("https") { Fetcher.checkUrl("http://example.org/a.json") }
        fails("https") { Fetcher.checkUrl("file:///etc/passwd") }
        fails("https") { Fetcher.checkUrl("example.org") }
        fails("valid") { Fetcher.checkUrl("https://") }
        fails("valid") { Fetcher.checkUrl("https://exa mple.org") }
        fails("password") { Fetcher.checkUrl("https://me:secret@example.org/a.json") }
    }

    @Test fun etagAndNotModified() {
        val url = serve { req, s ->
            if (req.contains("If-None-Match: \"v1\"", true)) s.send("304 Not Modified")
            else s.send("200 OK", "ETag: \"v1\"\r\nLast-Modified: Sat, 26 Dec 2026 00:00:00 GMT\r\n", "नेपाल")
        }
        val first = Fetcher.get(url, null, null)
        assertEquals("नेपाल", first.text)
        assertEquals("\"v1\"", first.etag)
        val second = Fetcher.get(url, first.etag, first.lastModified)
        assertNull(second.text)
        assertEquals("\"v1\"", second.etag)
        assertTrue(requests[1].contains("If-Modified-Since: Sat, 26 Dec 2026", true))
    }

    @Test fun httpErrors() {
        val url = serve { _, s -> s.send("404 Not Found") }
        fails("404") { Fetcher.get(url, null, null) }
    }

    @Test fun sizeLimitDeclaredAndUndeclared() {
        fails("too large") { Fetcher.get(serve { _, s -> s.send("200 OK", body = "x".repeat(200)) }, null, null, maxBytes = 100) }
        server!!.close()
        val url = serve { _, s -> // no Content-Length
            s.getOutputStream().write(("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n" + "x".repeat(200)).toByteArray())
        }
        fails("too large") { Fetcher.get(url, null, null, maxBytes = 100) }
    }

    @Test fun tricklingServerHitsDeadline() {
        val url = serve { _, s ->
            val o = s.getOutputStream()
            o.write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n".toByteArray())
            repeat(100) { o.write('x'.code); o.flush(); Thread.sleep(50) }
        }
        fails("too long") { Fetcher.get(url, null, null, totalMs = 300) }
    }

    @Test fun downloadKeepsOnlyIntactFiles() {
        val body = "a".repeat(50_000)
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(body.toByteArray()).joinToString("") { "%02x".format(it) }
        val f = java.io.File.createTempFile("patro", ".apk")
        val url = serve { _, s -> s.send("200 OK", body = body) }
        val seen = ArrayList<Int>()
        Fetcher.download(url, f, body.length, sha) { seen += it }
        assertEquals(body, f.readText())
        assertEquals(100, seen.last())
        fails("damaged") { Fetcher.download(url, f, body.length, "0".repeat(64)) {} }
        assertTrue(!f.exists())
        fails("damaged") { Fetcher.download(url, f, body.length - 1, sha) {} } // too long
        fails("damaged") { Fetcher.download(url, f, body.length + 1, sha) {} } // cut short
        assertTrue(!f.exists())
    }

    @Test fun readLimitedStripsBom() {
        assertEquals("{}", Fetcher.readLimited(ByteArrayInputStream("\uFEFF{}".toByteArray())))
    }
}
