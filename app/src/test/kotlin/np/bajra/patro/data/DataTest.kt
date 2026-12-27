package np.bajra.patro.data

import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.BuiltInCalendar
import np.bajra.patro.cal.CalendarTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

class DataTest {
    private val t = BuiltInCalendar.table

    private fun bad(json: String, expect: String) {
        try {
            DataFormat.parse(json, t)
            fail("accepted invalid data: $json")
        } catch (e: DataException) {
            assertTrue("message '${e.message}' should mention '$expect'", e.message!!.contains(expect, ignoreCase = true))
        }
    }

    @Test
    fun specExampleParses() {
        val y = DataFormat.parse(
            """{"schemaVersion":1,"year":2084,"status":"provisional","source":"x","monthDays":[],
               "events":[{"id":"nava-barsha","date":"2084-01-01","nameNe":"नयाँ वर्ष","nameEn":"Nepali New Year","holiday":true}],
               "tithi":{"2084-01-01":1}}""",
            t,
        ).single()
        assertEquals(2084, y.year)
        assertNull(y.monthDays) // empty array = not present
        assertEquals(1, y.events.size)
        assertEquals(1, y.tithi[BsDate(2084, 1, 1).packed])
    }

    @Test
    fun minimalFileParses() {
        val y = DataFormat.parse("""{"schemaVersion":1,"year":2083}""", t).single()
        assertTrue(y.events.isEmpty())
    }

    @Test
    fun rejectsInvalid() {
        bad("not json", "JSON")
        bad("""{"year":2083}""", "schemaVersion")
        bad("""{"schemaVersion":2,"year":2083}""", "schemaVersion")
        bad("""{"schemaVersion":1,"year":1990}""", "outside")
        bad("""{"schemaVersion":1}""", "year")
        bad("""{"schemaVersion":1,"year":2083,"monthDays":[31,31]}""", "exactly 12")
        bad("""{"schemaVersion":1,"year":2083,"monthDays":[31,31,32,31,31,31,30,29,30,29,30,40]}""", "between 29 and 32")
        bad("""{"schemaVersion":1,"year":2083,"monthDays":[29,29,29,29,29,29,29,29,29,29,29,29]}""", "365 or 366")
        bad("""{"schemaVersion":1,"year":2083,"status":"maybe"}""", "status")
        bad("""{"schemaVersion":1,"year":2083,"events":[{"id":"a","date":"2084-01-01","nameEn":"x"}]}""", "not in year")
        bad("""{"schemaVersion":1,"year":2083,"events":[{"id":"a","date":"2083-09-31","nameEn":"x"}]}""", "does not exist")
        bad("""{"schemaVersion":1,"year":2083,"events":[{"id":"a","date":"2083-01-01"}]}""", "nameNe or nameEn")
        bad("""{"schemaVersion":1,"year":2083,"events":[{"id":"a","date":"2083-01-01","nameEn":"x"},{"id":"a","date":"2083-01-02","nameEn":"y"}]}""", "duplicate")
        bad("""{"schemaVersion":1,"year":2083,"events":[{"id":"has space","date":"2083-01-01","nameEn":"x"}]}""", "id")
        bad("""{"schemaVersion":1,"year":2083,"events":[{"id":"a","date":"2083-01-01","nameEn":"x","holiday":"yes"}]}""", "holiday")
        bad("""{"schemaVersion":1,"year":2083,"tithi":{"2083-01-01":31}}""", "between 1 and 30")
        bad("""{"schemaVersion":1,"year":2083,"tithi":{"2083-1-1":3}}""", "invalid date")
        bad("""[{"schemaVersion":1,"year":2083},{"schemaVersion":1,"year":2083}]""", "twice")
        bad("""[{"schemaVersion":1,"year":2083},{"schemaVersion":1,"year":3000}]""", "Item 2")
    }

    @Test
    fun dateValidatedAgainstFileMonthDays() {
        // A file that changes Poush to 31 days may contain Poush 31.
        DataFormat.parse(
            """{"schemaVersion":1,"year":2083,"monthDays":[31,31,32,31,31,31,30,29,31,29,30,29],
               "events":[{"id":"a","date":"2083-09-31","nameEn":"x"}]}""",
            t,
        )
    }

    /** User edits on a day that only a source's month lengths allow must survive without that source. */
    @Test
    fun userEditsSurviveMonthLengthChange() {
        val json = """[{"schemaVersion":1,"year":2083,"events":[{"id":"user-1","date":"2083-09-31","nameEn":"x"},{"id":"user-2","date":"2083-09-01","nameEn":"y"}]}]"""
        bad(json, "does not exist")
        val y = DataFormat.parse(json, t, anyDay = true)
        assertEquals(2, y.single().events.size)
        val m = Merger.merge(t, listOf(Layer(U, y)))
        assertEquals(1, m.events.size) // the impossible date is skipped, not shown
    }

    @Test
    fun deeplyNestedJsonIsRejected() = bad("[".repeat(500_000), "JSON")

    @Test
    fun roundTripJson() {
        val y = DataFormat.parse(File(builtInDir(), "2083.json").readText(), t).single()
        val again = DataFormat.parse(DataFormat.toJsonArrayText(listOf(y)), t).single()
        assertEquals(y.events.size, again.events.size)
        assertEquals(y.monthDays!!.toList(), again.monthDays!!.toList())
        assertEquals(y.events.map { it.id }, again.events.map { it.id })
    }

    /** Built-in files must validate and agree with the built-in month table. */
    @Test
    fun builtInFilesValid() {
        val files = builtInDir().listFiles { f -> f.name.endsWith(".json") }!!
        assertTrue(files.isNotEmpty())
        for (f in files) {
            val y = DataFormat.parse(f.readText(), t).single()
            assertEquals(f.name, "${y.year}.json")
            y.monthDays?.let { md -> for (m in 1..12) assertEquals("${f.name} month $m", t.daysInMonth(y.year, m), md[m - 1]) }
        }
    }

    /** Every 2083 holiday whose weekday the Rajpatra states must fall on that weekday. */
    @Test
    fun rajpatra2083Weekdays() {
        val stated = mapOf(
            "2083-01-01" to DayOfWeek.TUESDAY, "2083-01-18" to DayOfWeek.FRIDAY, "2083-02-15" to DayOfWeek.FRIDAY,
            "2083-05-12" to DayOfWeek.FRIDAY, "2083-05-19" to DayOfWeek.FRIDAY, "2083-06-25" to DayOfWeek.SUNDAY,
            "2083-06-31" to DayOfWeek.SATURDAY, "2083-07-06" to DayOfWeek.FRIDAY, "2083-07-22" to DayOfWeek.SUNDAY,
            "2083-07-26" to DayOfWeek.THURSDAY, "2083-07-29" to DayOfWeek.SUNDAY, "2083-09-09" to DayOfWeek.THURSDAY,
            "2083-09-10" to DayOfWeek.FRIDAY, "2083-09-15" to DayOfWeek.WEDNESDAY, "2083-10-01" to DayOfWeek.FRIDAY,
            "2083-10-24" to DayOfWeek.SUNDAY, "2083-11-22" to DayOfWeek.SATURDAY, "2083-11-25" to DayOfWeek.TUESDAY,
            "2083-12-07" to DayOfWeek.SUNDAY, "2083-12-08" to DayOfWeek.MONDAY, "2083-05-13" to DayOfWeek.SATURDAY,
            "2083-05-29" to DayOfWeek.MONDAY, "2083-06-18" to DayOfWeek.SUNDAY, "2083-10-28" to DayOfWeek.THURSDAY,
            "2083-06-09" to DayOfWeek.FRIDAY, "2083-12-23" to DayOfWeek.TUESDAY, "2083-06-03" to DayOfWeek.SATURDAY,
            "2083-10-16" to DayOfWeek.SATURDAY, "2083-11-07" to DayOfWeek.FRIDAY, "2083-11-24" to DayOfWeek.MONDAY,
            "2083-08-17" to DayOfWeek.THURSDAY, "2083-09-27" to DayOfWeek.MONDAY, "2083-07-25" to DayOfWeek.WEDNESDAY,
            "2083-02-21" to DayOfWeek.THURSDAY, "2083-05-22" to DayOfWeek.MONDAY, "2083-05-23" to DayOfWeek.TUESDAY,
            "2083-05-10" to DayOfWeek.WEDNESDAY,
        )
        for ((d, dow) in stated) {
            assertEquals(d, dow, LocalDate.ofEpochDay(t.toEpochDay(BsDate.parse(d)!!)).dayOfWeek)
        }
    }

    private fun builtInDir(): File {
        var dir = File("").absoluteFile
        while (!File(dir, "data/assets/years").exists()) dir = dir.parentFile!!
        return File(dir, "data/assets/years")
    }

    // ------------------------------------------------------------------ merging

    private val B = SourceRef(SourceRef.Kind.BUILT_IN, "b", "b")
    private val S1 = SourceRef(SourceRef.Kind.SOURCE, "s1", "Source 1")
    private val S2 = SourceRef(SourceRef.Kind.SOURCE, "s2", "Source 2")
    private val U = SourceRef(SourceRef.Kind.USER, "u", "u")

    private fun ev(id: String, date: String, name: String, holiday: Boolean = false, hidden: Boolean = false) =
        EventRec(id, BsDate.parse(date)!!, name, name, holiday, null, null, hidden)

    private fun year(y: Int, vararg e: EventRec, tithi: Map<String, Int> = emptyMap(), md: IntArray? = null, status: String? = null) =
        YearData(y, status, null, md, e.toList(), tithi.mapKeys { BsDate.parse(it.key)!!.packed })

    @Test
    fun higherLayerOverridesById() {
        val m = Merger.merge(
            t,
            listOf(
                Layer(U, listOf(year(2083, ev("a", "2083-01-05", "user A")))),
                Layer(S1, listOf(year(2083, ev("a", "2083-01-02", "s1 A"), ev("b", "2083-01-03", "s1 B")))),
                Layer(B, listOf(year(2083, ev("a", "2083-01-01", "builtin A"), ev("c", "2083-01-04", "builtin C", holiday = true)))),
            ),
        )
        // "a" moved by the user to Baisakh 5, and appears only there
        assertTrue(m.eventsOn(BsDate(2083, 1, 1)).isEmpty())
        assertTrue(m.eventsOn(BsDate(2083, 1, 2)).isEmpty())
        assertEquals("user A", m.eventsOn(BsDate(2083, 1, 5)).single().rec.nameEn)
        assertEquals(U, m.eventsOn(BsDate(2083, 1, 5)).single().from)
        assertEquals(S1, m.eventsOn(BsDate(2083, 1, 3)).single().from)
        assertTrue(m.hasHoliday(BsDate(2083, 1, 4)))
        assertEquals(B, m.eventsOn(BsDate(2083, 1, 4)).single().from)
    }

    @Test
    fun hiddenEventsAndRestore() {
        val m = Merger.merge(
            t,
            listOf(
                Layer(U, listOf(year(2083, ev("c", "2083-01-04", "", hidden = true)))),
                Layer(B, listOf(year(2083, ev("c", "2083-01-04", "builtin C")))),
            ),
        )
        assertTrue(m.eventsOn(BsDate(2083, 1, 4)).isEmpty())
        assertEquals("c", m.hiddenByUser.single().rec.id)
    }

    @Test
    fun nextHolidaySkipsPlainEventsAndCrossesYears() {
        val m = Merger.merge(
            t,
            listOf(Layer(B, listOf(
                year(2083, ev("a", "2083-09-10", "past", holiday = true), ev("b", "2083-09-13", "plain"), ev("c", "2083-09-15", "next", holiday = true)),
                year(2084, ev("d", "2084-01-01", "new year", holiday = true)),
            ))),
        )
        assertEquals("next", m.nextHoliday(BsDate(2083, 9, 12))!!.second.rec.nameEn)
        assertEquals(BsDate(2084, 1, 1), m.nextHoliday(BsDate(2083, 9, 15))!!.first) // strictly after
        assertNull(m.nextHoliday(BsDate(2084, 1, 1)))
    }

    @Test
    fun sourceOrderIsPriority() {
        val layers = listOf(
            Layer(S1, listOf(year(2083, ev("x", "2083-02-01", "from s1")))),
            Layer(S2, listOf(year(2083, ev("x", "2083-02-01", "from s2")))),
        )
        assertEquals("from s1", Merger.merge(t, layers).eventsOn(BsDate(2083, 2, 1)).single().rec.nameEn)
        assertEquals("from s2", Merger.merge(t, layers.reversed()).eventsOn(BsDate(2083, 2, 1)).single().rec.nameEn)
    }

    @Test
    fun sameIdDifferentYearsAreIndependent() {
        val m = Merger.merge(
            t,
            listOf(
                Layer(U, listOf(year(2083, ev("dashain", "2083-07-04", "", hidden = true)))),
                Layer(B, listOf(year(2083, ev("dashain", "2083-07-04", "D83")), year(2084, ev("dashain", "2084-06-20", "D84")))),
            ),
        )
        assertTrue(m.eventsOn(BsDate(2083, 7, 4)).isEmpty())
        assertEquals("D84", m.eventsOn(BsDate(2084, 6, 20)).single().rec.nameEn)
    }

    @Test
    fun tithiOverridePriority() {
        val m = Merger.merge(
            t,
            listOf(
                Layer(U, listOf(year(2083, tithi = mapOf("2083-01-01" to 5)))),
                Layer(S1, listOf(year(2083, tithi = mapOf("2083-01-01" to 4, "2083-01-02" to 9)))),
            ),
        )
        assertEquals(5, m.tithi[BsDate(2083, 1, 1).packed]!!.value)
        assertEquals(U, m.tithi[BsDate(2083, 1, 1).packed]!!.from)
        assertEquals(9, m.tithi[BsDate(2083, 1, 2).packed]!!.value)
        assertNull(m.tithi[BsDate(2083, 1, 3).packed])
    }

    @Test
    fun monthDaysFromSourceOverrideTableAndStatus() {
        assertTrue(t.isProvisional(2085))
        val md = IntArray(12) { t.daysInMonth(2085, it + 1) }.also { it[0]--; it[11]++ }
        val m = Merger.merge(t, listOf(Layer(S1, listOf(year(2085, md = md, status = "official")))))
        assertFalse(m.table.isProvisional(2085))
        assertEquals(md[0], m.table.daysInMonth(2085, 1))
        assertEquals(t.toEpochDay(BsDate(2086, 1, 1)), m.table.toEpochDay(BsDate(2086, 1, 1))) // same year length
        assertEquals(S1, m.yearInfo[2085])
        assertEquals(CalendarTable.weekday(t.toEpochDay(BsDate(2086, 1, 1))), CalendarTable.weekday(m.table.toEpochDay(BsDate(2086, 1, 1))))
    }
}
