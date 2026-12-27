package np.bajra.patro.ui

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import np.bajra.patro.Prefs
import np.bajra.patro.R
import np.bajra.patro.cal.CalendarTable
import np.bajra.patro.cal.TithiCache
import np.bajra.patro.data.Repo
import np.bajra.patro.text.L10n
import java.time.LocalDate

/** The card under the month grid: full details of the selected day (today by default). */
object DayCard {

    fun create(a: Activity): LinearLayout = Ui.vertical(a, 16f).apply {
        background = GradientDrawable().apply {
            setColor(a.getColor(R.color.surface))
            cornerRadius = Ui.dp(a, 16f).toFloat()
            setStroke(Ui.dp(a, 1f), a.getColor(R.color.divider))
        }
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    fun fill(a: Activity, card: LinearLayout, epochDay: Long, today: Long) {
        card.removeAllViews()
        val prefs = Prefs.get(a)
        val l = prefs.l10n()
        val merged = Repo.merged
        val table = merged.table
        if (!table.isSupported(epochDay)) { card.visibility = View.GONE; return }
        card.visibility = View.VISIBLE
        val d = table.fromEpochDay(epochDay)
        val wd = CalendarTable.weekday(epochDay)
        val evs = merged.eventsOn(d)

        val top = Ui.horizontal(a)
        val dates = Ui.vertical(a)
        dates.addView(Ui.text(a, l.relativeDay(epochDay - today), 13f, R.color.accent, bold = true))
        dates.addView(Ui.text(a, l.bsDate(d.year, d.month, d.day), 21f, bold = true))
        dates.addView(Ui.text(a, "${l.weekday(wd)} · ${l.adDate(LocalDate.ofEpochDay(epochDay))}", 14f, R.color.text_secondary))
        top.addView(dates, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(Ui.button(a, l.edit) { Editing.menu(a, d, epochDay) })
        card.addView(top)

        val imported = merged.tithi[d.packed]
        val t = imported?.value ?: TithiCache.get(epochDay)
        val origin = imported?.let { Ui.sourceLabel(l, it.from) } ?: l.calculated
        card.addView(gap(a, Ui.text(a, "${l.tithi(t)}, ${l.paksha(t)}", 15f)))
        card.addView(Ui.text(a, "${l.tithiLabel} · $origin", 12f, R.color.text_secondary))

        for (ev in evs) {
            val name = l.eventName(ev.rec.nameNe, ev.rec.nameEn)
            val color = if (ev.rec.holiday) R.color.holiday else R.color.text
            card.addView(gap(a, Ui.text(a, if (ev.rec.holiday) "$name · ${l.holiday}" else name, 15f, color, bold = true)))
            val other = if (l.nepali) ev.rec.nameEn else ev.rec.nameNe
            if (other.isNotEmpty() && other != name) card.addView(Ui.text(a, other, 13f, R.color.text_secondary))
            l.note(ev.rec.noteNe, ev.rec.noteEn)?.let { card.addView(Ui.text(a, it, 13f, R.color.text_secondary)) }
            card.addView(Ui.text(a, "${l.source}: ${Ui.sourceLabel(l, ev.from)}", 12f, R.color.text_secondary))
        }
        if (prefs.isWeekend(wd) && evs.none { it.rec.holiday }) card.addView(gap(a, Ui.text(a, l.holiday, 14f, R.color.holiday)))
        if (epochDay == today) nextHoliday(l, today)?.let { card.addView(gap(a, Ui.text(a, it, 14f))) }
        if (table.isProvisional(d.year)) card.addView(gap(a, Ui.text(a, l.provisionalLong, 12f, R.color.text_secondary)))
    }

    private fun nextHoliday(l: L10n, today: Long): String? {
        val merged = Repo.merged
        val (date, ev) = merged.nextHoliday(merged.table.fromEpochDay(today)) ?: return null
        val days = merged.table.toEpochDay(date) - today
        return "${l.nextHoliday}: ${l.eventName(ev.rec.nameNe, ev.rec.nameEn)}, ${l.relativeDay(days)}"
    }

    private fun gap(a: Activity, v: View) = v.apply { setPadding(0, Ui.dp(a, 10f), 0, 0) }
}
