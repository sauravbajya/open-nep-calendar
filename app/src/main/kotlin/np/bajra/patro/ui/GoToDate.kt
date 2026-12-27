package np.bajra.patro.ui

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.RadioButton
import android.widget.RadioGroup
import np.bajra.patro.Prefs
import np.bajra.patro.R
import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.CalendarTable
import np.bajra.patro.data.Repo
import java.time.LocalDate
import java.time.YearMonth

/** Pick a BS or AD date, see the conversion, and jump to it. */
object GoToDate {

    fun show(a: Activity, viewYear: Int, viewMonth: Int, onGo: (BsDate) -> Unit) {
        val l = Prefs.get(a).l10n()
        val table = Repo.merged.table
        val box = Ui.vertical(a, 16f)

        val mode = RadioGroup(a).apply { orientation = RadioGroup.HORIZONTAL; gravity = Gravity.CENTER }
        val rbBs = RadioButton(a).apply { id = View.generateViewId(); text = l.bs; textSize = 16f }
        val rbAd = RadioButton(a).apply { id = View.generateViewId(); text = l.ad; textSize = 16f }
        mode.addView(rbBs); mode.addView(rbAd)
        box.addView(mode)

        val pickers = Ui.horizontal(a).apply { gravity = Gravity.CENTER }
        val py = NumberPicker(a)
        val pm = NumberPicker(a)
        val pd = NumberPicker(a)
        for (p in arrayOf(py, pm, pd)) {
            p.descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            pickers.addView(p, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        py.contentDescription = l.year; pm.contentDescription = l.month; pd.contentDescription = l.day
        box.addView(pickers)

        val result = Ui.text(a, "", 16f).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 12f), 0, 0) }
        box.addView(result)

        val firstAd = LocalDate.ofEpochDay(table.firstSupportedEpochDay)
        val lastAd = LocalDate.ofEpochDay(table.lastSupportedEpochDay)
        var bsMode = true
        var target: BsDate? = null

        fun digitsArray(from: Int, to: Int) = Array(to - from + 1) { l.digits(from + it) }

        fun setRange(p: NumberPicker, min: Int, max: Int, labels: Array<String>) {
            val v = p.value.coerceIn(min, max)
            p.displayedValues = null
            p.minValue = min; p.maxValue = max
            p.displayedValues = labels
            p.value = v
        }

        fun update() {
            if (bsMode) {
                setRange(pd, 1, table.daysInMonth(py.value, pm.value), digitsArray(1, table.daysInMonth(py.value, pm.value)))
                val d = BsDate(py.value, pm.value, pd.value)
                target = d
                val e = table.toEpochDay(d)
                result.text = "${l.ad}: ${l.adDate(LocalDate.ofEpochDay(e))}, ${l.weekday(CalendarTable.weekday(e))}"
            } else {
                val len = YearMonth.of(py.value, pm.value).lengthOfMonth()
                setRange(pd, 1, len, digitsArray(1, len))
                val e = LocalDate.of(py.value, pm.value, pd.value).toEpochDay()
                if (table.isSupported(e)) {
                    val d = table.fromEpochDay(e)
                    target = d
                    result.text = "${l.bs}: ${l.bsDate(d.year, d.month, d.day)}, ${l.weekday(CalendarTable.weekday(e))}"
                } else {
                    target = null
                    result.text = l.outOfRange
                }
            }
            result.setTextColor(a.getColor(if (target == null) R.color.holiday else R.color.text))
        }

        fun configure(bs: Boolean, epochDay: Long) {
            bsMode = bs
            if (bs) {
                val d = table.fromEpochDay(epochDay.coerceIn(table.firstSupportedEpochDay, table.lastSupportedEpochDay))
                setRange(py, table.firstYear, table.lastYear, digitsArray(table.firstYear, table.lastYear)); py.value = d.year
                setRange(pm, 1, 12, Array(12) { l.bsMonth(it + 1) }); pm.value = d.month
                setRange(pd, 1, table.daysInMonth(d.year, d.month), digitsArray(1, table.daysInMonth(d.year, d.month))); pd.value = d.day
            } else {
                val ad = LocalDate.ofEpochDay(epochDay)
                setRange(py, firstAd.year, lastAd.year, digitsArray(firstAd.year, lastAd.year)); py.value = ad.year
                setRange(pm, 1, 12, Array(12) { l.adMonth(it + 1) }); pm.value = ad.monthValue
                setRange(pd, 1, ad.lengthOfMonth(), digitsArray(1, ad.lengthOfMonth())); pd.value = ad.dayOfMonth
            }
            update()
        }

        val listener = NumberPicker.OnValueChangeListener { _, _, _ -> update() }
        py.setOnValueChangedListener(listener); pm.setOnValueChangedListener(listener); pd.setOnValueChangedListener(listener)

        val start = table.monthStartEpochDay(viewYear, viewMonth)
        rbBs.isChecked = true
        configure(true, start)
        mode.setOnCheckedChangeListener { _, id ->
            val current = target?.let { table.toEpochDay(it) } ?: start
            configure(id == rbBs.id, current)
        }

        AlertDialog.Builder(a)
            .setTitle(l.goTo)
            .setView(box)
            .setNegativeButton(l.cancel, null)
            .setPositiveButton(l.go) { _, _ -> target?.let(onGo) }
            .show()
    }

}
