package np.bajra.patro.data

import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.CalendarTable

/** Where a merged item came from, shown in day details. */
class SourceRef(val kind: Kind, val id: String, val label: String) {
    enum class Kind { BUILT_IN, SOURCE, USER }
}

class MergedEvent(val rec: EventRec, val from: SourceRef)

class TithiOverride(val value: Int, val from: SourceRef)

class Layer(val ref: SourceRef, val years: List<YearData>)

/** Result of merging all layers: the effective calendar table and per-date items. */
class Merged(
    val table: CalendarTable,
    /** Packed BsDate -> visible events (holidays first). */
    val events: Map<Int, List<MergedEvent>>,
    /** Packed BsDate -> imported tithi. */
    val tithi: Map<Int, TithiOverride>,
    /** Events hidden by the user layer, so they can be shown again. */
    val hiddenByUser: List<MergedEvent>,
    /** Year -> source label of the layer that supplied month lengths or status. */
    val yearInfo: Map<Int, SourceRef>,
) {
    fun eventsOn(d: BsDate): List<MergedEvent> = events[d.packed] ?: emptyList()
    fun hasHoliday(d: BsDate) = events[d.packed]?.any { it.rec.holiday } == true

    /** The first public holiday after [d], by date. Weekends are not counted. */
    fun nextHoliday(d: BsDate): Pair<BsDate, MergedEvent>? {
        var best = Int.MAX_VALUE
        for ((k, evs) in events) if (k > d.packed && k < best && evs.any { it.rec.holiday }) best = k
        val ev = events[best]?.first { it.rec.holiday } ?: return null
        return BsDate(best) to ev
    }

    companion object {
        fun empty(table: CalendarTable) = Merged(table, emptyMap(), emptyMap(), emptyList(), emptyMap())
    }
}

object Merger {
    /**
     * Merges layers in priority order, **highest first**: e.g. [user, source1, source2, builtIn].
     * For each (year, event id) the highest layer wins; a `hidden` event hides lower ones.
     * Month lengths and tithi values likewise come from the highest layer that supplies them.
     */
    fun merge(base: CalendarTable, layersHighestFirst: List<Layer>): Merged {
        var table = base
        val yearInfo = HashMap<Int, SourceRef>()
        // Month lengths: highest layer that supplies them for a year.
        val doneYears = HashSet<Int>()
        for (layer in layersHighestFirst) for (y in layer.years) {
            val md = y.monthDays ?: continue
            if (!doneYears.add(y.year)) continue
            table = table.withYearOverride(y.year, md, isProvisional = !y.isOfficial)
            yearInfo[y.year] = layer.ref
        }
        // A layer may mark a year official/provisional without monthDays.
        for (layer in layersHighestFirst) for (y in layer.years) {
            if (y.status == null || y.year in doneYears) continue
            doneYears += y.year
            val md = IntArray(12) { table.daysInMonth(y.year, it + 1) }
            table = table.withYearOverride(y.year, md, isProvisional = !y.isOfficial)
            yearInfo[y.year] = layer.ref
        }

        // Events: key "year/id" -> winning (event, ref)
        val winner = HashMap<String, MergedEvent>()
        val hiddenByUser = ArrayList<MergedEvent>()
        for (layer in layersHighestFirst.asReversed()) { // lowest first, higher layers overwrite
            for (y in layer.years) for (e in y.events) {
                val key = "${y.year}/${e.id}"
                if (e.hidden) {
                    val prev = winner.remove(key)
                    if (prev != null && layer.ref.kind == SourceRef.Kind.USER) hiddenByUser += prev
                } else {
                    winner[key] = MergedEvent(e, layer.ref)
                }
            }
        }
        val byDate = HashMap<Int, MutableList<MergedEvent>>()
        for (m in winner.values) {
            // Drop events that no longer exist after a month-length override.
            if (!table.isValid(m.rec.date)) continue
            byDate.getOrPut(m.rec.date.packed) { ArrayList(2) }.add(m)
        }
        for (l in byDate.values) l.sortWith(compareBy<MergedEvent>({ !it.rec.holiday }, { it.rec.id }))

        val tithi = HashMap<Int, TithiOverride>()
        for (layer in layersHighestFirst) for (y in layer.years) for ((k, v) in y.tithi) {
            if (k !in tithi) tithi[k] = TithiOverride(v, layer.ref)
        }
        return Merged(table, byDate, tithi, hiddenByUser, yearInfo)
    }
}
