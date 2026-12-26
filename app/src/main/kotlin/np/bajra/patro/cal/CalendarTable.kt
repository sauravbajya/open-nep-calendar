package np.bajra.patro.cal

/**
 * Lookup-table Bikram Sambat calendar. Month lengths are never computed by
 * formula: they come from [BuiltInCalendar] (verified data, see DATA_SOURCES.md),
 * optionally overridden per year by imported data files.
 *
 * Days are identified by "epoch day" (days since 1970-01-01, same as
 * java.time.LocalDate.toEpochDay), so AD conversion is exact and cheap.
 */
class CalendarTable(
    val firstYear: Int,
    /** 12 entries per year, starting at [firstYear]. */
    private val monthDays: ByteArray,
    /** Epoch day of [firstYear]-01-01 BS. */
    val firstEpochDay: Long,
    /** Years whose data is not yet officially confirmed. */
    private val provisional: Set<Int> = emptySet(),
) {
    val lastYear: Int = firstYear + monthDays.size / 12 - 1

    /** monthStart[i] = epoch day of the first day of month i (index = (year-firstYear)*12 + month-1). */
    private val monthStart = LongArray(monthDays.size + 1)

    init {
        require(monthDays.size % 12 == 0 && monthDays.isNotEmpty())
        var e = firstEpochDay
        for (i in monthDays.indices) {
            val n = monthDays[i].toInt()
            require(n in 29..32) { "Bad month length $n at index $i" }
            monthStart[i] = e
            e += n
        }
        monthStart[monthDays.size] = e
    }

    val firstSupportedEpochDay: Long get() = firstEpochDay
    val lastSupportedEpochDay: Long get() = monthStart[monthDays.size] - 1

    fun isSupportedYear(year: Int) = year in firstYear..lastYear
    fun isSupported(epochDay: Long) = epochDay in firstEpochDay..lastSupportedEpochDay
    fun isProvisional(year: Int) = year in provisional

    fun daysInMonth(year: Int, month: Int): Int {
        checkYm(year, month)
        return monthDays[(year - firstYear) * 12 + month - 1].toInt()
    }

    fun daysInYear(year: Int): Int {
        checkYm(year, 1)
        val i = (year - firstYear) * 12
        return (monthStart[i + 12] - monthStart[i]).toInt()
    }

    fun monthStartEpochDay(year: Int, month: Int): Long {
        checkYm(year, month)
        return monthStart[(year - firstYear) * 12 + month - 1]
    }

    fun isValid(d: BsDate): Boolean =
        isSupportedYear(d.year) && d.month in 1..12 && d.day in 1..daysInMonth(d.year, d.month)

    fun toEpochDay(d: BsDate): Long {
        require(isValid(d)) { "Unsupported or invalid BS date $d" }
        return monthStartEpochDay(d.year, d.month) + d.day - 1
    }

    fun fromEpochDay(epochDay: Long): BsDate {
        require(isSupported(epochDay)) { "Epoch day $epochDay outside supported range" }
        // Binary search for the last month start <= epochDay.
        var lo = 0
        var hi = monthDays.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (monthStart[mid] <= epochDay) lo = mid else hi = mid - 1
        }
        val year = firstYear + lo / 12
        val month = lo % 12 + 1
        val day = (epochDay - monthStart[lo]).toInt() + 1
        return BsDate(year, month, day)
    }

    /** Returns a new table with one year's month lengths replaced (from an imported data file). */
    fun withYearOverride(year: Int, days: IntArray, isProvisional: Boolean): CalendarTable {
        require(isSupportedYear(year) && days.size == 12)
        val copy = monthDays.copyOf()
        for (m in 0 until 12) copy[(year - firstYear) * 12 + m] = days[m].toByte()
        val prov = if (isProvisional) provisional + year else provisional - year
        return CalendarTable(firstYear, copy, firstEpochDay, prov)
    }

    private fun checkYm(year: Int, month: Int) {
        require(isSupportedYear(year) && month in 1..12) { "Unsupported BS year/month $year-$month" }
    }

    companion object {
        /** 0 = Sunday ... 6 = Saturday, for an epoch day. 1970-01-01 was a Thursday. */
        fun weekday(epochDay: Long): Int = Math.floorMod(epochDay + 4, 7L).toInt()
    }
}
