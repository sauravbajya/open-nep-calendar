package np.bajra.patro.ui

import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.CalendarTable
import np.bajra.patro.cal.TithiCache
import np.bajra.patro.data.Merged
import np.bajra.patro.text.L10n
import java.time.LocalDate

/**
 * Everything the month grid draws, precomputed once per month/data/language change so that
 * MonthView.onDraw only reads arrays (no allocation, no conversion work).
 */
class MonthModel(
    val year: Int,
    val month: Int,
    merged: Merged,
    l: L10n,
    todayEpochDay: Long,
    isWeekend: (Int) -> Boolean,
) {
    val table: CalendarTable = merged.table
    val days = table.daysInMonth(year, month)
    val firstEpochDay = table.monthStartEpochDay(year, month)
    /** Column (0 = Sunday) of day 1. */
    val offset = CalendarTable.weekday(firstEpochDay)
    val rows = (offset + days + 6) / 7
    val provisional = table.isProvisional(year)

    // Per day (index = day - 1)
    val bsText = Array(days) { l.digits(it + 1) }
    val adText = arrayOfNulls<String>(days)
    val tithiText = arrayOfNulls<String>(days)
    val tithiValue = IntArray(days)
    val tithiImported = BooleanArray(days)
    val holiday = BooleanArray(days)
    val hasEvent = BooleanArray(days)
    val weekend = BooleanArray(days)
    val description = arrayOfNulls<String>(days)
    val todayIndex: Int

    val title: String
    val subtitle: String

    init {
        var ti = -1
        var firstAd: LocalDate? = null
        var lastAd: LocalDate? = null
        for (i in 0 until days) {
            val e = firstEpochDay + i
            if (e == todayEpochDay) ti = i
            val ad = LocalDate.ofEpochDay(e)
            if (i == 0) firstAd = ad
            if (i == days - 1) lastAd = ad
            adText[i] = if (ad.dayOfMonth == 1) l.adMonthShort(ad.monthValue) + " " + l.digits(1) else l.digits(ad.dayOfMonth)
            val d = BsDate(year, month, i + 1)
            val imported = merged.tithi[d.packed]
            val t = imported?.value ?: TithiCache.get(e)
            tithiValue[i] = t
            tithiImported[i] = imported != null
            tithiText[i] = l.tithi(t)
            val evs = merged.eventsOn(d)
            holiday[i] = evs.any { it.rec.holiday }
            hasEvent[i] = evs.isNotEmpty()
            val wd = CalendarTable.weekday(e)
            weekend[i] = isWeekend(wd)
            // Accessibility description: full spoken date and contents.
            val sb = StringBuilder()
            sb.append(l.bsDate(year, month, i + 1)).append(", ").append(l.weekday(wd)).append(". ")
            sb.append(l.adDate(ad)).append(". ")
            sb.append(l.tithiLabel).append(' ').append(l.tithi(t)).append(", ").append(l.paksha(t)).append(". ")
            if (e == todayEpochDay) sb.append(l.today).append(". ")
            if (holiday[i] || weekend[i]) sb.append(l.holiday).append(". ")
            for (ev in evs) sb.append(l.eventName(ev.rec.nameNe, ev.rec.nameEn)).append(". ")
            description[i] = sb.toString()
        }
        todayIndex = ti
        title = l.bsMonth(month) + " " + l.digits(year)
        val a = firstAd!!
        val b = lastAd!!
        subtitle = if (a.year == b.year) {
            "${l.adMonthShort(a.monthValue)} / ${l.adMonthShort(b.monthValue)} ${l.digits(b.year)}"
        } else {
            "${l.adMonthShort(a.monthValue)} ${l.digits(a.year)} / ${l.adMonthShort(b.monthValue)} ${l.digits(b.year)}"
        }
    }

    fun epochDayOf(dayIndex: Int) = firstEpochDay + dayIndex
}
