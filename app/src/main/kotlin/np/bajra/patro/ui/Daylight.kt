package np.bajra.patro.ui

import java.time.LocalTime
import java.time.ZonedDateTime

/** Light and dark by the clock, for the Auto mode. Fixed hours, so it needs no location. */
object Daylight {
    const val DAWN = 6
    const val DUSK = 18

    fun isDark(time: LocalTime) = time.hour < DAWN || time.hour >= DUSK

    /** The next change between light and dark after [now], in epoch millis. */
    fun next(now: ZonedDateTime): Long {
        val today = now.toLocalDate()
        return sequenceOf(today.atTime(DAWN, 0), today.atTime(DUSK, 0), today.plusDays(1).atTime(DAWN, 0))
            .map { it.atZone(now.zone).toInstant() }.first { it > now.toInstant() }.toEpochMilli()
    }
}
