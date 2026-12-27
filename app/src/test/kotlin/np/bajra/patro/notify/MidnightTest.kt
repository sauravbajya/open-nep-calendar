package np.bajra.patro.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class MidnightTest {
    private fun at(zone: String, ldt: String) = ZonedDateTime.of(LocalDateTime.parse(ldt), ZoneId.of(zone))
    private fun local(ms: Long, zone: String) = Instant.ofEpochMilli(ms).atZone(ZoneId.of(zone)).toLocalDateTime()

    @Test
    fun kathmandu() {
        val t = Midnight.next(at("Asia/Kathmandu", "2026-12-26T19:30:00"))
        assertEquals(LocalDateTime.parse("2026-12-27T00:01:00"), local(t, "Asia/Kathmandu"))
        assertEquals(Instant.parse("2026-12-26T18:16:00Z").toEpochMilli(), t) // UTC+05:45
    }

    @Test
    fun justBeforeAndAfterMidnight() {
        assertEquals(LocalDateTime.parse("2026-12-27T00:01:00"), local(Midnight.next(at("Asia/Kathmandu", "2026-12-26T23:59:59")), "Asia/Kathmandu"))
        // Fired at 00:01: next is the following midnight, never the same one again
        assertEquals(LocalDateTime.parse("2026-12-28T00:01:00"), local(Midnight.next(at("Asia/Kathmandu", "2026-12-27T00:01:00")), "Asia/Kathmandu"))
        assertEquals(LocalDateTime.parse("2026-12-28T00:01:00"), local(Midnight.next(at("Asia/Kathmandu", "2026-12-27T00:00:00")), "Asia/Kathmandu"))
    }

    @Test
    fun alwaysInTheFutureAndOnTheNextDate() {
        for (zone in listOf("Asia/Kathmandu", "America/New_York", "Europe/London", "Australia/Sydney", "America/Santiago", "Pacific/Chatham")) {
            var now = at(zone, "2026-01-01T00:00:00")
            repeat(800) {
                val t = Midnight.next(now)
                assertTrue(t > now.toInstant().toEpochMilli())
                assertEquals("$zone $now", now.toLocalDate().plusDays(1), Instant.ofEpochMilli(t).atZone(now.zone).toLocalDate())
                now = now.plusHours(11).plusMinutes(7)
            }
        }
    }

    @Test
    fun dstTransitionDays() {
        // America/Santiago: clocks skip from 00:00 to 01:00 on 2026-09-06; the day starts at 01:00.
        val t = Midnight.next(at("America/Santiago", "2026-09-05T20:00:00"))
        assertEquals(LocalDate.parse("2026-09-06"), Instant.ofEpochMilli(t).atZone(ZoneId.of("America/Santiago")).toLocalDate())
        // New York spring forward 2026-03-08 at 02:00: midnight still exists.
        assertEquals(LocalDateTime.parse("2026-03-08T00:01:00"), local(Midnight.next(at("America/New_York", "2026-03-07T22:00:00")), "America/New_York"))
    }
}
