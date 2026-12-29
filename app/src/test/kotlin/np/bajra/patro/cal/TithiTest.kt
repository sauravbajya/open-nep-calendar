package np.bajra.patro.cal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class TithiTest {

    private fun jd(iso: String): Double =
        java.time.Instant.parse(iso).epochSecond / 86400.0 + 2440587.5

    @Test
    fun sunriseKathmanduIsPlausible() {
        // Kathmandu sunrise is ~05:08 NPT around the June solstice and ~06:55 NPT in early January.
        val june = LocalDate.of(2026, 6, 21).toEpochDay()
        val jan = LocalDate.of(2027, 1, 5).toEpochDay()
        fun localMinutes(e: Long): Double {
            val jdUt = Tithi.sunriseJdUt(e)
            val secs = ((jdUt - 2440587.5) * 86400.0).toLong()
            val t = java.time.Instant.ofEpochSecond(secs).atOffset(ZoneOffset.ofHoursMinutes(5, 45)).toLocalTime()
            return t.hour * 60.0 + t.minute + t.second / 60.0
        }
        val j = localMinutes(june)
        val w = localMinutes(jan)
        assertTrue("June sunrise $j", j in (5 * 60.0 + 0)..(5 * 60.0 + 16))
        assertTrue("January sunrise $w", w in (6 * 60.0 + 45)..(7 * 60.0 + 2))
    }

    @Test
    fun newAndFullMoonInstants() {
        // Published instants (UTC). Elongation must be ~0 at new moon and ~180 at full moon.
        val newMoon = jd("2026-03-19T01:23:00Z")
        val fullMoon = jd("2026-03-03T11:38:00Z")
        val en = Tithi.elongation(newMoon)
        val ef = Tithi.elongation(fullMoon)
        assertTrue("new moon elongation $en", en < 0.05 || en > 359.95)
        assertTrue("full moon elongation $ef", kotlin.math.abs(ef - 180.0) < 0.05)
    }

    private class Cmp(val total: Int, val mismatches: Int, val report: String)

    private fun compare(resource: String, tithiColumn: Int, nameFilter: ((List<String>) -> Int?)? = null): Cmp {
        val lines = javaClass.classLoader!!.getResourceAsStream(resource)!!
            .bufferedReader().readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        var total = 0
        var mismatch = 0
        val report = StringBuilder()
        for (l in lines) {
            val cols = l.split(',')
            val published = nameFilter?.invoke(cols) ?: cols[tithiColumn].toInt()
            val e = LocalDate.parse(cols[0]).toEpochDay()
            val calc = Tithi.atSunrise(e)
            total++
            if (calc != published) {
                mismatch++
                // Minutes from sunrise to the nearest tithi boundary (elongation moves ~0.5 deg/hour).
                val el = Tithi.elongation(Tithi.sunriseJdUt(e)) % 12.0
                val mins = minOf(el, 12.0 - el) / 0.5 * 60
                report.append("  ${cols[0]}: published $published, calculated $calc, boundary ~${"%.0f".format(mins)} min from sunrise\n")
            }
        }
        return Cmp(total, mismatch, report.toString())
    }

    private val names = listOf(
        "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami", "Shasthi", "Saptami", "Ashtami",
        "Nawami", "Dashami", "Ekadashi", "Dwadashi", "Trayodashi", "Chaturdashi",
    )

    /** Drik Panchang (Kathmandu) sample: the reference for the mismatch report. */
    @Test
    fun compareWithDrikPanchang() {
        val c = compare("drik_tithi.csv", 1)
        println("Tithi vs Drik Panchang (Kathmandu): ${c.total} days, ${c.mismatches} mismatches\n${c.report}")
        assertTrue(c.total >= 60)
        assertTrue("too many mismatches vs Drik: ${c.mismatches}/${c.total}", c.mismatches * 100 <= c.total * 3)
    }

    /** Hamro Patro's data isn't ours to publish, so the file is git-ignored; without it these tests are skipped. */
    private fun assumeHamroData() =
        assumeTrue("hamro_tithi.csv is not here", javaClass.classLoader!!.getResource("hamro_tithi.csv") != null)

    /** Hamro Patro panchanga tithi index, BS 2079-2083. */
    @Test
    fun compareWithHamroPanchanga() {
        assumeHamroData()
        val c = compare("hamro_tithi.csv", 2)
        println("Tithi vs Hamro Patro panchanga index: ${c.total} days, ${c.mismatches} mismatches\n${c.report}")
        assertTrue(c.total > 1800)
        assertTrue("too many mismatches vs Hamro: ${c.mismatches}/${c.total}", c.mismatches * 100 <= c.total * 2)
    }

    /**
     * Hamro Patro's displayed tithi name. Informational only: it disagrees with Hamro's own
     * panchanga index and with Drik Panchang on a number of days (see DATA_SOURCES.md).
     */
    @Test
    fun reportHamroDisplayedName() {
        assumeHamroData()
        val c = compare("hamro_tithi.csv", 2) { cols ->
            val raw = cols[2].toInt()
            when (val n = cols[3]) {
                "Purnima" -> 15
                "Aunshi" -> 30
                else -> {
                    val i = names.indexOf(n) + 1
                    if (i == 0) raw else {
                        fun dist(a: Int) = minOf(kotlin.math.abs(a - raw), 30 - kotlin.math.abs(a - raw))
                        if (dist(i) <= dist(i + 15)) i else i + 15
                    }
                }
            }
        }
        println("Tithi vs Hamro Patro displayed name: ${c.total} days, ${c.mismatches} mismatches")
    }

    /**
     * Festivals in the official 2083 Rajpatra are fixed by tithi (udaya tithi, i.e. at sunrise).
     * Only festivals decided by the sunrise tithi are asserted; night-tithi festivals
     * (Shivaratri, Laxmi Puja) follow other rules.
     */
    @Test
    fun rajpatra2083FestivalTithis() {
        val t = BuiltInCalendar.table
        val expected = mapOf(
            "2083-01-18" to 15, // Buddha Jayanti: Baisakh Purnima
            "2083-05-12" to 15, // Janai Purnima
            "2083-05-13" to 16, // Gai Jatra: Bhadra Krishna Pratipada
            "2083-05-19" to 23, // Krishna Janmashtami: Krishna Ashtami
            "2083-05-29" to 3,  // Haritalika Teej: Shukla Tritiya
            "2083-06-09" to 14, // Indra Jatra: Ananta Chaturdashi
            "2083-06-25" to 1,  // Ghatasthapana: Ashwin Shukla Pratipada
            "2083-07-04" to 10, // Vijaya Dashami
            "2083-09-09" to 15, // Dhanya / Yomari Purnima
            "2083-10-28" to 5,  // Basanta Panchami
        )
        for ((d, tithi) in expected) {
            assertEquals("tithi on $d", tithi, Tithi.atSunrise(t.toEpochDay(BsDate.parse(d)!!)))
        }
    }

    @Test
    fun valuesInRange() {
        var e = LocalDate.of(1943, 4, 14).toEpochDay()
        val end = LocalDate.of(2034, 4, 13).toEpochDay()
        while (e <= end) { assertTrue(Tithi.atSunrise(e) in 1..30); e += 13 }
        assertEquals(Tithi.atSunrise(e), Tithi.atSunrise(e)) // deterministic
    }
}
