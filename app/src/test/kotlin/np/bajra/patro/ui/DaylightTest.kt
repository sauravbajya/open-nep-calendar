package np.bajra.patro.ui

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DaylightTest {
    private fun next(zone: String, now: String): LocalDateTime {
        val z = ZoneId.of(zone)
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(Daylight.next(LocalDateTime.parse(now).atZone(z))), z)
    }

    @Test
    fun darkFromSixToSix() {
        for (t in listOf("00:00", "05:59:59", "18:00", "23:59")) assertTrue(t, Daylight.isDark(LocalTime.parse(t)))
        for (t in listOf("06:00", "12:00", "17:59:59")) assertFalse(t, Daylight.isDark(LocalTime.parse(t)))
    }

    @Test
    fun nextChangeIsAlwaysLater() {
        val z = "Asia/Kathmandu"
        assertEquals(LocalDateTime.parse("2026-12-30T06:00"), next(z, "2026-12-30T05:59:59"))
        assertEquals(LocalDateTime.parse("2026-12-30T18:00"), next(z, "2026-12-30T06:00:00"))
        assertEquals(LocalDateTime.parse("2026-12-31T06:00"), next(z, "2026-12-30T18:00:00"))
        assertEquals(LocalDateTime.parse("2027-01-01T06:00"), next(z, "2026-12-31T23:00:00"))
    }

    @Test
    fun keepsLocalHoursOverDaylightSaving() =
        assertEquals(LocalDateTime.parse("2026-03-08T06:00"), next("America/New_York", "2026-03-07T22:00:00"))
}
