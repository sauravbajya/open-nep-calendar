package np.bajra.patro.notify

import java.time.ZonedDateTime

object Midnight {
    /** Delay after local midnight, so the alarm fires on the new date even with clock jitter. */
    const val SLACK_MINUTES = 1L

    /** The first instant of the next local date, plus [SLACK_MINUTES], in epoch millis. */
    fun next(now: ZonedDateTime): Long =
        now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusMinutes(SLACK_MINUTES).toInstant().toEpochMilli()
}
