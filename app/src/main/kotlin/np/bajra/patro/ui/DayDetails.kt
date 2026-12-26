package np.bajra.patro.ui

import android.app.Activity
import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.ScrollView
import np.bajra.patro.Prefs
import np.bajra.patro.R
import np.bajra.patro.cal.CalendarTable
import np.bajra.patro.cal.TithiCache
import np.bajra.patro.data.Repo
import java.time.LocalDate

/** Full details for one day: dates, tithi (with its origin), events (with their sources). */
object DayDetails {

    fun show(a: Activity, epochDay: Long) {
        val prefs = Prefs.get(a)
        val l = prefs.l10n()
        val merged = Repo.merged
        val table = merged.table
        if (!table.isSupported(epochDay)) return
        val d = table.fromEpochDay(epochDay)
        val ad = LocalDate.ofEpochDay(epochDay)
        val wd = CalendarTable.weekday(epochDay)

        val box = Ui.vertical(a, 20f)
        box.addView(Ui.text(a, l.bsDate(d.year, d.month, d.day), 22f, bold = true))
        box.addView(Ui.text(a, "${l.weekday(wd)} · ${l.adDate(ad)}", 15f, R.color.text_secondary))
        if (table.isProvisional(d.year)) box.addView(Ui.text(a, l.provisionalLong, 12f, R.color.text_secondary))

        val imported = merged.tithi[d.packed]
        val t = imported?.value ?: TithiCache.get(epochDay)
        val origin = imported?.let { Ui.sourceLabel(l, it.from) } ?: l.calculated
        box.addView(space(a))
        box.addView(Ui.text(a, "${l.tithiLabel}: ${l.tithi(t)}, ${l.paksha(t)}", 16f))
        box.addView(Ui.text(a, "${l.source}: $origin", 12f, R.color.text_secondary))

        val evs = merged.eventsOn(d)
        if (evs.isNotEmpty()) box.addView(space(a))
        for (ev in evs) {
            val color = if (ev.rec.holiday) R.color.holiday else R.color.text
            val name = l.eventName(ev.rec.nameNe, ev.rec.nameEn)
            box.addView(Ui.text(a, if (ev.rec.holiday) "$name · ${l.holiday}" else name, 16f, color, bold = ev.rec.holiday).apply {
                setPadding(0, Ui.dp(a, 6f), 0, 0)
            })
            val other = if (l.nepali) ev.rec.nameEn else ev.rec.nameNe
            if (other.isNotEmpty() && other != name) box.addView(Ui.text(a, other, 13f, R.color.text_secondary))
            l.note(ev.rec.noteNe, ev.rec.noteEn)?.let { box.addView(Ui.text(a, it, 13f, R.color.text_secondary)) }
            box.addView(Ui.text(a, "${l.source}: ${Ui.sourceLabel(l, ev.from)}", 12f, R.color.text_secondary))
        }
        if (prefs.isWeekend(wd) && evs.none { it.rec.holiday }) {
            box.addView(space(a))
            box.addView(Ui.text(a, l.holiday, 14f, R.color.holiday))
        }

        val scroll = ScrollView(a)
        scroll.addView(box)
        val dialog = AlertDialog.Builder(a).setView(scroll).setPositiveButton(l.close, null)
        Editing.addButtons(a, dialog, d, epochDay)
        dialog.show()
    }

    private fun space(a: Activity) = android.view.View(a).apply { layoutParams = LinearLayout.LayoutParams(1, Ui.dp(a, 12f)) }
}
