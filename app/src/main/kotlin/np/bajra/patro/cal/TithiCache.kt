package np.bajra.patro.cal

/**
 * Lazily computed calculated tithi per day across the supported range. One byte per day
 * (~33 KB); a day is computed the first time it is asked for and then reused.
 */
object TithiCache {
    private val first = BuiltInCalendar.table.firstSupportedEpochDay
    private val last = BuiltInCalendar.table.lastSupportedEpochDay
    private val cache = ByteArray((last - first + 1).toInt())

    fun get(epochDay: Long): Int {
        if (epochDay < first || epochDay > last) return Tithi.atSunrise(epochDay)
        val i = (epochDay - first).toInt()
        val c = cache[i].toInt()
        if (c != 0) return c
        val t = Tithi.atSunrise(epochDay)
        cache[i] = t.toByte()
        return t
    }
}
