package np.bajra.patro.cal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class CalendarTableTest {
    private val t = BuiltInCalendar.table

    private fun ad(s: String) = LocalDate.parse(s).toEpochDay()
    private fun bs(s: String) = BsDate.parse(s)!!

    @Test
    fun coversRequiredRange() {
        assertEquals(2000, t.firstYear)
        assertTrue(t.lastYear >= 2090)
    }

    @Test
    fun roundTripEverySupportedDay() {
        var count = 0
        var prev: BsDate? = null
        for (e in t.firstSupportedEpochDay..t.lastSupportedEpochDay) {
            val d = t.fromEpochDay(e)
            assertTrue("invalid $d", t.isValid(d))
            assertEquals("round trip $d", e, t.toEpochDay(d))
            // Consecutive days must step by exactly one BS day, rolling over month/year correctly.
            prev?.let { p ->
                if (d.day == 1) {
                    assertEquals(t.daysInMonth(p.year, p.month), p.day)
                    if (d.month == 1) assertEquals(p.year + 1, d.year) else assertEquals(p.month + 1, d.month)
                } else {
                    assertEquals(p.day + 1, d.day); assertEquals(p.month, d.month); assertEquals(p.year, d.year)
                }
            }
            prev = d
            count++
        }
        var expected = 0
        for (y in t.firstYear..t.lastYear) expected += t.daysInYear(y)
        assertEquals(expected, count)
    }

    @Test
    fun roundTripEveryBsDate() {
        for (y in t.firstYear..t.lastYear) for (m in 1..12) for (d in 1..t.daysInMonth(y, m)) {
            val b = BsDate(y, m, d)
            assertEquals(b, t.fromEpochDay(t.toEpochDay(b)))
        }
    }

    @Test
    fun monthAndYearBoundaries() {
        for (y in t.firstYear..t.lastYear) for (m in 1..12) {
            if (y == t.lastYear && m == 12) continue
            val last = BsDate(y, m, t.daysInMonth(y, m))
            val next = t.fromEpochDay(t.toEpochDay(last) + 1)
            assertEquals(1, next.day)
            assertEquals(if (m == 12) 1 else m + 1, next.month)
            assertEquals(if (m == 12) y + 1 else y, next.year)
        }
        assertFalse(t.isValid(BsDate(2083, 9, 31))) // Poush 2083 has 30 days
        assertFalse(t.isValid(BsDate(1999, 12, 30)))
        assertFalse(t.isSupported(t.firstSupportedEpochDay - 1))
        assertFalse(t.isSupported(t.lastSupportedEpochDay + 1))
    }

    @Test
    fun yearLengthsArePlausible() {
        for (y in t.firstYear..t.lastYear) assertTrue("$y: ${t.daysInYear(y)}", t.daysInYear(y) in 365..366)
    }

    /** Pairs from independent published sources (see DATA_SOURCES.md). */
    @Test
    fun knownPairs() {
        val pairs = listOf(
            "2000-01-01" to "1943-04-14", // epoch used by every source; Hamro Patro
            "2062-02-01" to "2005-05-14", // Hamro Patro (resolves nepali-datetime conflict)
            "2083-01-01" to "2026-04-14", // Nepal Rajpatra 2082-11-18: Baisakh 1, Tuesday
            "2083-02-14" to "2026-05-28", // Bakar Eid, MoHA announcement / news, Thursday
            "2083-05-23" to "2026-09-08", // Gen-Z Shahid Diwas, Cabinet decision / news
            "2083-09-10" to "2026-12-25", // Christmas, Rajpatra: Poush 10
            "2083-09-11" to "2026-12-26", // moha.gov.np header, Saturday Poush 11, 2083
            "2083-11-25" to "2027-03-09", // Gyalpo Lhosar, embassy list
        )
        for ((b, a) in pairs) {
            assertEquals("$b -> $a", ad(a), t.toEpochDay(bs(b)))
            assertEquals("$a -> $b", bs(b), t.fromEpochDay(ad(a)))
        }
    }

    /** The 2083 Rajpatra lists every Saturday of the year; every one must fall on a Saturday. */
    @Test
    fun rajpatra2083Saturdays() {
        val sats = mapOf(
            1 to intArrayOf(5, 12, 19, 26), 2 to intArrayOf(2, 9, 16, 23, 30), 3 to intArrayOf(6, 13, 20, 27),
            4 to intArrayOf(2, 9, 16, 23, 30), 5 to intArrayOf(6, 13, 20, 27), 6 to intArrayOf(3, 10, 17, 24, 31),
            7 to intArrayOf(7, 14, 21, 28), 8 to intArrayOf(5, 12, 19, 26), 9 to intArrayOf(4, 11, 18, 25),
            10 to intArrayOf(2, 9, 16, 23), 11 to intArrayOf(1, 8, 15, 22, 29), 12 to intArrayOf(6, 13, 20, 27),
        )
        var n = 0
        for (m in 1..12) {
            for (d in sats.getValue(m)) {
                val e = t.toEpochDay(BsDate(2083, m, d))
                assertEquals("2083-$m-$d", 6, CalendarTable.weekday(e)); n++
            }
            // And there are no other Saturdays in that month.
            var count = 0
            for (d in 1..t.daysInMonth(2083, m)) if (CalendarTable.weekday(t.toEpochDay(BsDate(2083, m, d))) == 6) count++
            assertEquals("Saturdays in month $m", sats.getValue(m).size, count)
        }
        assertEquals(52, n)
    }

    @Test
    fun weekdayMatchesJavaTime() {
        var e = t.firstSupportedEpochDay
        while (e <= t.lastSupportedEpochDay) {
            val dow = LocalDate.ofEpochDay(e).dayOfWeek
            val expected = if (dow == DayOfWeek.SUNDAY) 0 else dow.value
            assertEquals(expected, CalendarTable.weekday(e))
            e += 97
        }
    }

    @Test
    fun overrideShiftsLaterYears() {
        val days = IntArray(12) { t.daysInMonth(2085, it + 1) }
        days[11] += 1 // pretend Chaitra 2085 gets one more day
        val t2 = t.withYearOverride(2085, days, isProvisional = false)
        assertEquals(t.toEpochDay(BsDate(2085, 12, 1)), t2.toEpochDay(BsDate(2085, 12, 1)))
        assertEquals(t.toEpochDay(BsDate(2086, 1, 1)) + 1, t2.toEpochDay(BsDate(2086, 1, 1)))
        assertFalse(t2.isProvisional(2085))
    }

    @Test
    fun parseAndFormat() {
        assertEquals(BsDate(2083, 1, 1), BsDate.parse("2083-01-01"))
        assertEquals("2083-09-11", BsDate(2083, 9, 11).key())
        assertEquals(null, BsDate.parse("2083-13-01"))
        assertEquals(null, BsDate.parse("2083-1-1"))
    }
}
