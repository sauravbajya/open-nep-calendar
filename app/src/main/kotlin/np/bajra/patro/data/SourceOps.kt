package np.bajra.patro.data

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import np.bajra.patro.cal.BuiltInCalendar
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Everything that changes the list of user sources or the user's edits file.
 * Downloads run on their own thread so a slow server never delays the calendar; results are
 * validated completely before the cached copy is replaced (on the Repo io thread).
 */
object SourceOps {
    private const val MAX_SOURCES = 20
    private val net: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "patro-net").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    /** Runs [work] on the network thread and reports null or an error message on the main thread. */
    private fun background(done: (String?) -> Unit, work: () -> Unit) = net.execute {
        val error = try { work(); null } catch (e: Exception) { e.message ?: e.javaClass.simpleName }
        main.post { done(error) }
    }

    fun addUrl(ctx: Context, name: String, input: String, done: (String?) -> Unit) {
        val app = ctx.applicationContext
        background(done) {
            val url = Fetcher.checkUrl(input)
            Repo.loadBlocking(app)
            if (Repo.sources.any { it.url == url }) throw DataException("This URL has already been added")
            val r = Fetcher.get(url, null, null)
            val label = name.trim().ifEmpty { Uri.parse(url).host ?: url }
            add(app, label, url, r.text!!, r)
        }
    }

    fun importFile(ctx: Context, uri: Uri, done: (String?) -> Unit) {
        val app = ctx.applicationContext
        background(done) {
            Repo.loadBlocking(app)
            add(app, displayName(app, uri), null, readUri(app, uri), null)
        }
    }

    private fun add(ctx: Context, name: String, url: String?, text: String, r: Fetcher.Result?) {
        val years = DataFormat.parse(text, BuiltInCalendar.table)
        Repo.changeSources(ctx) { list ->
            if (list.size >= MAX_SOURCES) throw DataException("Too many sources (limit $MAX_SOURCES)")
            if (url != null && list.any { it.url == url }) throw DataException("This URL has already been added")
            val now = System.currentTimeMillis()
            val m = SourceMeta(
                UUID.randomUUID().toString(), name.take(80), url, true, r?.etag, r?.lastModified,
                checkedAt = now, updatedAt = now, years = years.map { it.year }.sorted(),
            )
            Repo.writeText(Repo.sourceFile(ctx, m.id), text)
            list.add(0, m) // the newest source gets the highest priority; the user can reorder
        }
    }

    /** Refreshes one source, or every enabled URL source when [id] is null. */
    fun refresh(ctx: Context, id: String?, done: (String?) -> Unit) {
        val app = ctx.applicationContext
        background(done) { refreshBlocking(app, id) }
    }

    /** Runs [refreshBlocking] on the network thread, then [done] on that thread (for the refresh job). */
    fun refreshInBackground(ctx: Context, done: () -> Unit) {
        val app = ctx.applicationContext
        net.execute { try { refreshBlocking(app, null) } catch (e: Exception) { /* recorded per source */ } finally { done() } }
    }

    private fun refreshBlocking(ctx: Context, id: String?) {
        Repo.loadBlocking(ctx)
        val errors = ArrayList<String>()
        for (m in Repo.sources) {
            val url = m.url ?: continue
            if (if (id != null) m.id != id else !m.enabled) continue
            var fresh: Fetcher.Result? = null
            var years: List<YearData>? = null
            val error = try {
                // Only ask conditionally if the cached copy is really there.
                val cached = Repo.sourceFile(ctx, m.id).baseFile.exists()
                fresh = Fetcher.get(url, if (cached) m.etag else null, if (cached) m.lastModified else null)
                years = fresh.text?.let { DataFormat.parse(it, BuiltInCalendar.table) }
                null
            } catch (e: DataException) { e.message }
            if (error != null) errors += "${m.name}: $error"
            Repo.changeSources(ctx) { list ->
                val i = list.indexOfFirst { it.id == m.id }
                if (i < 0) return@changeSources // removed meanwhile
                val now = System.currentTimeMillis()
                val c = list[i].copy()
                c.checkedAt = now
                c.error = error
                val text = fresh?.text
                if (error == null && text != null) {
                    Repo.writeText(Repo.sourceFile(ctx, m.id), text)
                    c.etag = fresh!!.etag; c.lastModified = fresh!!.lastModified
                    c.updatedAt = now
                    c.years = years!!.map { it.year }.sorted()
                }
                list[i] = c
            }
        }
        if (errors.isNotEmpty()) throw DataException(errors.joinToString("\n"))
    }

    fun setEnabled(ctx: Context, id: String, on: Boolean, done: (String?) -> Unit) = change(ctx, done) { list ->
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) list[i] = list[i].copy().apply { enabled = on }
    }

    fun moveUp(ctx: Context, id: String, done: (String?) -> Unit) = change(ctx, done) { list ->
        val i = list.indexOfFirst { it.id == id }
        if (i > 0) list.add(i - 1, list.removeAt(i))
    }

    fun remove(ctx: Context, id: String, done: (String?) -> Unit) {
        val app = ctx.applicationContext
        background(done) {
            Repo.changeSources(app) { list -> list.removeAll { it.id == id } }
            Repo.sourceFile(app, id).delete()
        }
    }

    private fun change(ctx: Context, done: (String?) -> Unit, block: (MutableList<SourceMeta>) -> Unit) {
        val app = ctx.applicationContext
        // Not on the network thread: toggling must not wait for a running download.
        Repo.changeSourcesAsync(app, block) { e -> main.post { done(e?.let { it.message ?: it.javaClass.simpleName }) } }
    }

    // ---------------------------------------------------------------- the user's own edits

    fun exportEdits(ctx: Context, uri: Uri, done: (String?) -> Unit) {
        val app = ctx.applicationContext
        background(done) {
            val text = DataFormat.toJsonArrayText(Repo.userYearsSnapshot(app))
            val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw DataException("Can't write to this file")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
    }

    fun importEdits(ctx: Context, uri: Uri, done: (String?) -> Unit) {
        val app = ctx.applicationContext
        background(done) {
            Repo.replaceUserData(app, DataFormat.parse(readUri(app, uri), BuiltInCalendar.table, anyDay = true))
        }
    }

    private fun readUri(ctx: Context, uri: Uri): String =
        (ctx.contentResolver.openInputStream(uri) ?: throw DataException("Can't read this file")).use { Fetcher.readLimited(it) }

    private fun displayName(ctx: Context, uri: Uri): String = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null } ?: "file"
}
