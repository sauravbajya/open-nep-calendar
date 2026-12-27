package np.bajra.patro.data

import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.CalendarTable
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/** One event as stored in a data file. [hidden] is only meaningful in higher layers (hides a lower-layer event). */
class EventRec(
    val id: String,
    val date: BsDate,
    val nameNe: String,
    val nameEn: String,
    val holiday: Boolean,
    val noteNe: String?,
    val noteEn: String?,
    val hidden: Boolean = false,
)

/** The contents of one per-year data file (schemaVersion 1). */
class YearData(
    val year: Int,
    val status: String?,
    val source: String?,
    val monthDays: IntArray?,
    val events: List<EventRec>,
    /** Packed BsDate -> tithi 1..30. */
    val tithi: Map<Int, Int>,
) {
    val isOfficial get() = status == "official"
}

class DataException(message: String) : Exception(message)

/**
 * Parses and validates data files. Everything is checked before anything is accepted,
 * so a bad file never replaces a good cached copy.
 *
 * Accepted input: a single year object, or a JSON array of year objects (each a different year).
 */
object DataFormat {
    const val SCHEMA_VERSION = 1
    const val MAX_BYTES = 1_000_000
    private const val MAX_EVENTS = 2000
    private const val MAX_TEXT = 300
    private val ID_RE = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
    private val STATUSES = setOf("official", "provisional", "unofficial")

    /**
     * [anyDay] accepts any day up to 32 without checking the month's length. Used for the user's own
     * edits: a date may exist only because a source changed the month lengths, and losing that source
     * must not make the edits file invalid. The merger skips dates that don't exist.
     */
    @Throws(DataException::class)
    fun parse(text: String, table: CalendarTable, anyDay: Boolean = false): List<YearData> {
        if (text.length > MAX_BYTES) throw DataException("File is too large (limit 1 MB)")
        val root = try {
            JSONTokener(text).nextValue()
        } catch (e: JSONException) {
            throw DataException("Not valid JSON: ${e.message}")
        } catch (e: StackOverflowError) {
            throw DataException("Not valid JSON: nested too deeply")
        }
        val years = when (root) {
            is JSONObject -> listOf(parseYear(root, table, anyDay))
            is JSONArray -> {
                if (root.length() == 0) throw DataException("Empty list")
                (0 until root.length()).map {
                    val o = root.opt(it) as? JSONObject ?: throw DataException("Item ${it + 1} is not an object")
                    try { parseYear(o, table, anyDay) } catch (e: DataException) { throw DataException("Item ${it + 1}: ${e.message}") }
                }
            }
            else -> throw DataException("Expected a JSON object")
        }
        val seen = HashSet<Int>()
        for (y in years) if (!seen.add(y.year)) throw DataException("Year ${y.year} appears twice")
        return years
    }

    private fun parseYear(o: JSONObject, table: CalendarTable, anyDay: Boolean): YearData {
        val sv = o.opt("schemaVersion")
        if (sv !is Int) throw DataException("Missing or invalid schemaVersion")
        if (sv != SCHEMA_VERSION) throw DataException("Unsupported schemaVersion $sv (this app reads $SCHEMA_VERSION)")
        val year = o.opt("year") as? Int ?: throw DataException("Missing or invalid year")
        if (!table.isSupportedYear(year)) throw DataException("Year $year is outside the supported range ${table.firstYear}–${table.lastYear}")

        val status = optString(o, "status")
        if (status != null && status !in STATUSES) throw DataException("status must be one of $STATUSES")
        val source = optString(o, "source")

        var monthDays: IntArray? = null
        if (o.has("monthDays") && !o.isNull("monthDays")) {
            val a = o.opt("monthDays") as? JSONArray ?: throw DataException("monthDays must be an array")
            if (a.length() != 0) {
                if (a.length() != 12) throw DataException("monthDays must have exactly 12 numbers (has ${a.length()})")
                monthDays = IntArray(12) {
                    val v = a.opt(it) as? Int ?: throw DataException("monthDays[${it + 1}] is not a whole number")
                    if (v !in 29..32) throw DataException("monthDays[${it + 1}] = $v is not between 29 and 32")
                    v
                }
                val total = monthDays.sum()
                if (total !in 365..366) throw DataException("monthDays add up to $total days; a BS year has 365 or 366")
            }
        }
        fun daysIn(m: Int) = if (anyDay) 32 else monthDays?.get(m - 1) ?: table.daysInMonth(year, m)
        fun checkDate(s: String?, what: String): BsDate {
            val d = s?.let { BsDate.parse(it) } ?: throw DataException("$what: invalid date \"$s\" (expected yyyy-mm-dd)")
            if (d.year != year) throw DataException("$what: date $s is not in year $year")
            if (d.day > daysIn(d.month)) throw DataException("$what: ${d.key()} does not exist (month has ${daysIn(d.month)} days)")
            return d
        }

        val events = ArrayList<EventRec>()
        if (o.has("events") && !o.isNull("events")) {
            val a = o.opt("events") as? JSONArray ?: throw DataException("events must be an array")
            if (a.length() > MAX_EVENTS) throw DataException("Too many events (limit $MAX_EVENTS)")
            val ids = HashSet<String>()
            for (i in 0 until a.length()) {
                val e = a.opt(i) as? JSONObject ?: throw DataException("events[${i + 1}] is not an object")
                val where = "events[${i + 1}]"
                val id = optString(e, "id") ?: throw DataException("$where: missing id")
                if (!ID_RE.matches(id)) throw DataException("$where: id \"$id\" must be 1–64 letters, digits, . _ -")
                if (!ids.add(id)) throw DataException("$where: duplicate id \"$id\"")
                val date = checkDate(optString(e, "date"), "$where ($id)")
                val hidden = e.optBoolean("hidden", false)
                val ne = optString(e, "nameNe") ?: ""
                val en = optString(e, "nameEn") ?: ""
                if (!hidden && ne.isBlank() && en.isBlank()) throw DataException("$where ($id): needs nameNe or nameEn")
                if (e.has("holiday") && e.opt("holiday") !is Boolean) throw DataException("$where ($id): holiday must be true or false")
                val note = optString(e, "note")?.trim()?.ifEmpty { null }
                val noteNe = optString(e, "noteNe")?.trim()?.ifEmpty { null } ?: note
                val noteEn = optString(e, "noteEn")?.trim()?.ifEmpty { null } ?: note
                events += EventRec(id, date, ne.trim(), en.trim(), e.optBoolean("holiday", false), noteNe, noteEn, hidden)
            }
        }

        val tithi = HashMap<Int, Int>()
        if (o.has("tithi") && !o.isNull("tithi")) {
            val t = o.opt("tithi") as? JSONObject ?: throw DataException("tithi must be an object of date: number")
            val keys = t.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val d = checkDate(k, "tithi")
                val v = t.opt(k) as? Int ?: throw DataException("tithi[$k] is not a whole number")
                if (v !in 1..30) throw DataException("tithi[$k] = $v is not between 1 and 30")
                tithi[d.packed] = v
            }
        }
        return YearData(year, status, source, monthDays, events, tithi)
    }

    private fun optString(o: JSONObject, k: String): String? {
        if (!o.has(k) || o.isNull(k)) return null
        val v = o.opt(k) as? String ?: throw DataException("$k must be text")
        if (v.length > MAX_TEXT) throw DataException("$k is too long")
        return v
    }

    fun toJson(y: YearData): JSONObject {
        val o = JSONObject()
        o.put("schemaVersion", SCHEMA_VERSION)
        o.put("year", y.year)
        y.status?.let { o.put("status", it) }
        y.source?.let { o.put("source", it) }
        y.monthDays?.let { md -> o.put("monthDays", JSONArray().also { a -> md.forEach { a.put(it) } }) }
        val ev = JSONArray()
        for (e in y.events) {
            val j = JSONObject()
            j.put("id", e.id); j.put("date", e.date.key())
            if (e.hidden) j.put("hidden", true)
            if (e.nameNe.isNotEmpty()) j.put("nameNe", e.nameNe)
            if (e.nameEn.isNotEmpty()) j.put("nameEn", e.nameEn)
            if (e.holiday) j.put("holiday", true)
            e.noteNe?.let { j.put("noteNe", it) }
            e.noteEn?.let { j.put("noteEn", it) }
            ev.put(j)
        }
        o.put("events", ev)
        if (y.tithi.isNotEmpty()) {
            val t = JSONObject()
            for (k in y.tithi.keys.sorted()) t.put(BsDate(k).key(), y.tithi.getValue(k))
            o.put("tithi", t)
        }
        return o
    }

    fun toJsonArrayText(years: List<YearData>): String =
        JSONArray().also { a -> years.sortedBy { it.year }.forEach { a.put(toJson(it)) } }.toString(2)
}
