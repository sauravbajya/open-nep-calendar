package np.bajra.patro.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException

/** Conditional HTTP download with a size limit, socket timeouts and an overall deadline. */
object Fetcher {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val TOTAL_TIMEOUT_MS = 60_000L

    /** [text] is null when the server answered 304 Not Modified. */
    class Result(val text: String?, val etag: String?, val lastModified: String?)

    /** Accepts only well-formed https:// URLs with a host and no embedded credentials. */
    @Throws(DataException::class)
    fun checkUrl(input: String): String {
        val s = input.trim()
        val u = try { URI(s) } catch (e: Exception) { throw DataException("Not a valid URL") }
        if (!"https".equals(u.scheme, ignoreCase = true)) throw DataException("Only https:// URLs are allowed")
        if (u.host.isNullOrEmpty()) throw DataException("Not a valid URL")
        if (u.userInfo != null) throw DataException("URLs containing a user name or password are not allowed")
        return s
    }

    @Throws(DataException::class)
    fun get(url: String, etag: String?, lastModified: String?, maxBytes: Int = DataFormat.MAX_BYTES, totalMs: Long = TOTAL_TIMEOUT_MS): Result {
        val start = URL(url)
        val deadline = System.nanoTime() + totalMs * 1_000_000
        val c = start.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = CONNECT_TIMEOUT_MS
            c.readTimeout = READ_TIMEOUT_MS
            c.useCaches = false
            c.instanceFollowRedirects = true // never crosses https -> http
            c.setRequestProperty("Accept", "application/json, */*;q=0.5")
            c.setRequestProperty("User-Agent", "Patro")
            etag?.let { c.setRequestProperty("If-None-Match", it) }
            lastModified?.let { c.setRequestProperty("If-Modified-Since", it) }
            val code = c.responseCode
            if (c.url.protocol != start.protocol) throw DataException("The server redirected to an insecure address")
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED && (etag != null || lastModified != null)) return Result(null, etag, lastModified)
            if (code in 300..399) throw DataException("The server redirected to an address that can't be followed (HTTP $code)")
            if (code != HttpURLConnection.HTTP_OK) throw DataException("The server answered HTTP $code")
            if (c.contentLength > maxBytes) throw DataException("File is too large (limit 1 MB)")
            val text = c.inputStream.use { readLimited(it, maxBytes, deadline) }
            return Result(text, c.getHeaderField("ETag"), c.getHeaderField("Last-Modified"))
        } catch (e: SocketTimeoutException) {
            throw DataException("The server took too long to answer")
        } catch (e: UnknownHostException) {
            throw DataException("Server not found. Check the address and your internet connection")
        } catch (e: IOException) {
            throw DataException("Download failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            c.disconnect()
        }
    }

    /** Reads UTF-8 text, refusing more than [maxBytes]; [deadlineNanos] stops servers that trickle data. */
    @Throws(IOException::class, DataException::class)
    fun readLimited(input: InputStream, maxBytes: Int = DataFormat.MAX_BYTES, deadlineNanos: Long = Long.MAX_VALUE): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > maxBytes) throw DataException("File is too large (limit 1 MB)")
            if (deadlineNanos != Long.MAX_VALUE && System.nanoTime() - deadlineNanos > 0) throw DataException("The server took too long to answer")
        }
        return String(out.toByteArray(), Charsets.UTF_8).removePrefix("\uFEFF")
    }
}
