package np.bajra.patro.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.widget.Toast
import np.bajra.patro.Prefs
import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.BuiltInCalendar
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Metadata for one user source (URL or imported file). List order = priority, first is highest. */
class SourceMeta(
    val id: String,
    var name: String,
    val url: String?, // null for imported files
    var enabled: Boolean = true,
    var etag: String? = null,
    var lastModified: String? = null,
    var checkedAt: Long = 0,
    var updatedAt: Long = 0,
    var error: String? = null,
    var years: List<Int> = emptyList(),
) {
    /** Published lists are read by the UI thread, so changes are made on a copy. */
    fun copy() = SourceMeta(id, name, url, enabled, etag, lastModified, checkedAt, updatedAt, error, years)

    fun toJson() = JSONObject().apply {
        put("id", id); put("name", name); url?.let { put("url", it) }; put("enabled", enabled)
        etag?.let { put("etag", it) }; lastModified?.let { put("lastModified", it) }
        put("checkedAt", checkedAt); put("updatedAt", updatedAt); error?.let { put("error", it) }
        put("years", JSONArray().also { a -> years.forEach { a.put(it) } })
    }

    companion object {
        fun fromJson(o: JSONObject) = SourceMeta(
            o.getString("id"), o.optString("name"), if (o.has("url")) o.getString("url") else null,
            o.optBoolean("enabled", true), o.optStringOrNull("etag"), o.optStringOrNull("lastModified"),
            o.optLong("checkedAt"), o.optLong("updatedAt"), o.optStringOrNull("error"),
            o.optJSONArray("years")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList(),
        )

        private fun JSONObject.optStringOrNull(k: String) = if (has(k) && !isNull(k)) getString(k) else null
    }
}

/**
 * Loads and merges the three data layers off the main thread and publishes the result.
 * All file I/O runs on [io]; the UI reads [merged] and listens for changes.
 */
object Repo {
    val io: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "patro-io").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Runnable>()

    @Volatile var merged: Merged = Merged.empty(BuiltInCalendar.table); private set
    @Volatile var loaded = false; private set
    @Volatile var sources: List<SourceMeta> = emptyList(); private set

    // io-thread state
    private var builtIn: List<YearData>? = null
    private val userEvents = HashMap<Int, MutableList<EventRec>>()
    private val userTithi = HashMap<Int, MutableMap<Int, Int>>()
    private var userLoaded = false

    fun addListener(r: Runnable) = listeners.add(r)
    fun removeListener(r: Runnable) = listeners.remove(r)

    /** Ensures data is loaded; [then] runs on the main thread afterwards. */
    fun load(ctx: Context, then: Runnable? = null) {
        val app = ctx.applicationContext
        io.execute {
            if (!loaded) reloadNow(app, notify = false)
            then?.let { main.post(it) }
        }
    }

    /** Synchronous load for background components (receivers, jobs) already off the main thread. */
    fun loadBlocking(ctx: Context): Merged {
        if (loaded) return merged
        val f = io.submit { if (!loaded) reloadNow(ctx.applicationContext, notify = false) }
        f.get()
        return merged
    }

    fun reload(ctx: Context) {
        val app = ctx.applicationContext
        io.execute { reloadNow(app, notify = true) }
    }

    private fun dir(ctx: Context) = File(ctx.filesDir, "sources").apply { mkdirs() }
    private fun userFile(ctx: Context) = AtomicFile(File(ctx.filesDir, "user.json"))
    private fun indexFile(ctx: Context) = AtomicFile(File(dir(ctx), "index.json"))
    fun sourceFile(ctx: Context, id: String) = AtomicFile(File(dir(ctx), "$id.json"))

    private fun readText(f: AtomicFile): String? = try {
        if (!f.baseFile.exists()) null else String(f.readFully(), Charsets.UTF_8)
    } catch (e: Exception) { null }

    fun writeText(f: AtomicFile, text: String) {
        val out = f.startWrite()
        try { out.write(text.toByteArray(Charsets.UTF_8)); f.finishWrite(out) } catch (e: Exception) { f.failWrite(out); throw e }
    }

    private fun reloadNow(ctx: Context, notify: Boolean) {
        val base = BuiltInCalendar.table
        if (builtIn == null) {
            val list = ArrayList<YearData>()
            val names = ctx.assets.list("years") ?: emptyArray()
            for (n in names.sorted()) {
                if (!n.endsWith(".json")) continue
                val text = ctx.assets.open("years/$n").use { String(it.readBytes(), Charsets.UTF_8) }
                list += DataFormat.parse(text, base) // built-in data is validated by unit tests
            }
            builtIn = list
        }
        if (!userLoaded) {
            readText(userFile(ctx))?.let { t ->
                try {
                    for (y in DataFormat.parse(t, base, anyDay = true)) {
                        userEvents[y.year] = y.events.toMutableList()
                        if (y.tithi.isNotEmpty()) userTithi[y.year] = HashMap(y.tithi)
                    }
                } catch (e: DataException) {
                    // Should not happen (only this app writes it), but never let the next edit destroy it.
                    try { userFile(ctx).baseFile.copyTo(File(ctx.filesDir, "user.json.bad"), overwrite = true) } catch (e2: Exception) { }
                }
            }
            userLoaded = true
        }
        val metas = readText(indexFile(ctx))?.let { t ->
            try { JSONArray(t).let { a -> (0 until a.length()).map { SourceMeta.fromJson(a.getJSONObject(it)) } } } catch (e: Exception) { null }
        } ?: emptyList()
        sources = metas

        val layers = ArrayList<Layer>()
        layers += Layer(SourceRef(SourceRef.Kind.USER, "user", "user"), userYears())
        for (m in metas) {
            if (!m.enabled) continue
            val text = readText(sourceFile(ctx, m.id)) ?: continue
            val years = try { DataFormat.parse(text, base) } catch (e: DataException) { continue }
            layers += Layer(SourceRef(SourceRef.Kind.SOURCE, m.id, m.name), years)
        }
        layers += Layer(SourceRef(SourceRef.Kind.BUILT_IN, "builtin", "builtin"), builtIn!!)
        merged = Merger.merge(base, layers)
        loaded = true
        if (notify) {
            main.post { for (l in listeners) l.run() }
            np.bajra.patro.notify.Tray.refreshAsync(ctx, np.bajra.patro.notify.Tray.Reason.DATA)
        }
    }

    private fun userYears(): List<YearData> {
        val years = (userEvents.keys + userTithi.keys).toSortedSet()
        return years.map { y -> YearData(y, null, null, null, userEvents[y].orEmpty().toList(), userTithi[y].orEmpty().toMap()) }
    }

    fun userYearsSnapshot(ctx: Context): List<YearData> = io.submit<List<YearData>> {
        if (!loaded) reloadNow(ctx.applicationContext, false); userYears()
    }.get()

    private fun saveUser(ctx: Context) {
        val years = userYears().filter { it.events.isNotEmpty() || it.tithi.isNotEmpty() }
        writeText(userFile(ctx), DataFormat.toJsonArrayText(years))
    }

    // ---------------------------------------------------------------- user edits (all async on io)

    /** Adds or replaces a user-layer event (same id overrides lower layers). */
    fun putUserEvent(ctx: Context, e: EventRec) = edit(ctx) {
        val list = userEvents.getOrPut(e.date.year) { ArrayList() }
        list.removeAll { it.id == e.id }
        list += e
    }

    /** Hides a lower-layer event by id, or deletes a user-added one. */
    fun hideEvent(ctx: Context, m: MergedEvent) = edit(ctx) {
        val y = m.rec.date.year
        val list = userEvents.getOrPut(y) { ArrayList() }
        list.removeAll { it.id == m.rec.id }
        if (m.from.kind != SourceRef.Kind.USER || !isUserCreatedId(m.rec.id)) {
            list += EventRec(m.rec.id, m.rec.date, "", "", false, null, null, hidden = true)
        }
    }

    /** Events the user created get ids starting with "user-"; other user-layer ids override lower layers. */
    fun isUserCreatedId(id: String) = id.startsWith("user-")

    fun unhide(ctx: Context, year: Int, id: String) = edit(ctx) {
        userEvents[year]?.removeAll { it.id == id && it.hidden }
    }

    fun setUserTithi(ctx: Context, d: BsDate, value: Int?) = edit(ctx) {
        val map = userTithi.getOrPut(d.year) { HashMap() }
        if (value == null) map.remove(d.packed) else map[d.packed] = value
    }

    /** Drops the user's version of an event, so the lower layers show through again. */
    fun revert(ctx: Context, year: Int, id: String) = edit(ctx) {
        userEvents[year]?.removeAll { it.id == id }
    }

    /** Replaces all user edits with imported data (validated by caller). */
    fun replaceUserData(ctx: Context, years: List<YearData>) = edit(ctx) {
        userEvents.clear(); userTithi.clear()
        for (y in years) {
            userEvents[y.year] = y.events.toMutableList()
            if (y.tithi.isNotEmpty()) userTithi[y.year] = HashMap(y.tithi)
        }
    }

    private fun edit(ctx: Context, block: () -> Unit) {
        val app = ctx.applicationContext
        io.execute {
            if (!loaded) reloadNow(app, false)
            try {
                block()
                saveUser(app)
            } catch (e: Exception) {
                // Could not save (e.g. storage full): go back to what is on disk and say so.
                userEvents.clear(); userTithi.clear(); userLoaded = false
                main.post { Toast.makeText(app, Prefs.get(app).l10n().notSaved, Toast.LENGTH_LONG).show() }
            }
            reloadNow(app, notify = true)
        }
    }

    // ---------------------------------------------------------------- source metadata (io thread only)

    private fun saveSourcesIndex(ctx: Context, list: List<SourceMeta>) {
        writeText(indexFile(ctx), JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString())
        sources = list
    }

    /** Edits the source list on the io thread, saves it and re-merges. [done] gets the failure, if any. */
    fun changeSourcesAsync(ctx: Context, block: (MutableList<SourceMeta>) -> Unit, done: (Exception?) -> Unit) {
        val app = ctx.applicationContext
        io.execute {
            val error = try {
                if (!loaded) reloadNow(app, false)
                val list = sources.toMutableList()
                block(list)
                saveSourcesIndex(app, list)
                reloadNow(app, notify = true)
                null
            } catch (e: Exception) { e }
            done(error)
        }
    }

    /** Blocking version, for callers already on another background thread. */
    fun changeSources(ctx: Context, block: (MutableList<SourceMeta>) -> Unit) {
        val result = java.util.concurrent.SynchronousQueue<Array<Exception?>>()
        changeSourcesAsync(ctx, block) { result.put(arrayOf(it)) }
        result.take()[0]?.let { throw it }
    }
}
