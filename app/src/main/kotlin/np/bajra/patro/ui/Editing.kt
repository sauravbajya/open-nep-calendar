package np.bajra.patro.ui

import android.app.Activity
import android.app.AlertDialog
import android.text.InputFilter
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import np.bajra.patro.Prefs
import np.bajra.patro.R
import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.TithiCache
import np.bajra.patro.data.EventRec
import np.bajra.patro.data.MergedEvent
import np.bajra.patro.data.Repo
import np.bajra.patro.data.SourceRef
import java.util.UUID

/** Editing actions for one day: add, change, hide or restore events, and override the tithi. */
object Editing {

    fun addButtons(a: Activity, b: AlertDialog.Builder, d: BsDate, epochDay: Long) {
        b.setNeutralButton(Prefs.get(a).l10n().edit) { _, _ -> menu(a, d, epochDay) }
    }

    private fun menu(a: Activity, d: BsDate, epochDay: Long) {
        val l = Prefs.get(a).l10n()
        val merged = Repo.merged
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        fun item(label: String, action: () -> Unit) { labels += label; actions += action }

        item(l.addEvent) { editor(a, d, null) }
        for (ev in merged.eventsOn(d)) {
            val name = l.eventName(ev.rec.nameNe, ev.rec.nameEn)
            val own = Repo.isUserCreatedId(ev.rec.id) && ev.from.kind == SourceRef.Kind.USER
            item("${l.edit}: $name") { editor(a, d, ev) }
            if (ev.from.kind == SourceRef.Kind.USER && !own) item("${l.revert}: $name") { Repo.revert(a, d.year, ev.rec.id) }
            item("${if (own) l.delete else l.hide}: $name") { Repo.hideEvent(a, ev) }
        }
        for (ev in merged.hiddenByUser) {
            if (ev.rec.date != d) continue
            item("${l.unhide}: ${l.eventName(ev.rec.nameNe, ev.rec.nameEn)}") { Repo.unhide(a, d.year, ev.rec.id) }
        }
        val override = merged.tithi[d.packed]
        item(l.setTithi) { pickTithi(a, d, override?.value ?: TithiCache.get(epochDay)) }
        if (override?.from?.kind == SourceRef.Kind.USER) item(l.clearTithi) { Repo.setUserTithi(a, d, null) }

        AlertDialog.Builder(a).setTitle(l.bsDate(d.year, d.month, d.day))
            .setItems(labels.toTypedArray()) { _, i -> actions[i]() }
            .setNegativeButton(l.cancel, null).show()
    }

    private fun pickTithi(a: Activity, d: BsDate, current: Int) {
        val l = Prefs.get(a).l10n()
        val names = Array(30) { "${l.paksha(it + 1)} · ${l.tithi(it + 1)}" }
        AlertDialog.Builder(a).setTitle(l.setTithi)
            .setSingleChoiceItems(names, current - 1) { dialog, i -> Repo.setUserTithi(a, d, i + 1); dialog.dismiss() }
            .setNegativeButton(l.cancel, null).show()
    }

    private fun editor(a: Activity, d: BsDate, ev: MergedEvent?) {
        val l = Prefs.get(a).l10n()
        val old = ev?.rec
        val box = Ui.vertical(a, 20f)
        fun field(label: String, value: String, max: Int = 200): EditText {
            box.addView(Ui.text(a, label, 13f, R.color.text_secondary))
            val e = EditText(a).apply {
                setText(value); contentDescription = label
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                filters = arrayOf(InputFilter.LengthFilter(max))
            }
            box.addView(e, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            return e
        }
        val ne = field(l.nameNe, old?.nameNe ?: "")
        val en = field(l.nameEn, old?.nameEn ?: "")
        val oldNote = l.note(old?.noteNe, old?.noteEn) ?: ""
        val note = field(l.note, oldNote, 300)
        val date = field(l.date, d.key(), 10).apply { inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE }
        val holiday = CheckBox(a).apply { text = l.isHoliday; isChecked = old?.holiday ?: false }
        box.addView(holiday)

        val dialog = AlertDialog.Builder(a).setTitle(if (old == null) l.addEvent else l.edit)
            .setView(ScrollView(a).apply { addView(box) })
            .setPositiveButton(l.save, null).setNegativeButton(l.cancel, null).show()
        // Own click handler, so invalid input keeps the dialog open.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val nameNe = ne.text.toString().trim()
            val nameEn = en.text.toString().trim()
            val on = BsDate.parse(date.text.toString().trim())
            when {
                nameNe.isEmpty() && nameEn.isEmpty() -> Toast.makeText(a, l.nameRequired, Toast.LENGTH_SHORT).show()
                on == null || !Repo.merged.table.isValid(on) -> { date.error = l.badDate; date.requestFocus() }
                else -> {
                    val n = note.text.toString().trim()
                    val same = n == oldNote // keep both languages when untouched
                    // An override keeps the id; a new event, or one moved to another year, gets its own.
                    val id = if (old != null && (on.year == old.date.year || Repo.isUserCreatedId(old.id))) old.id else "user-${UUID.randomUUID()}"
                    val rec = EventRec(
                        id, on, nameNe, nameEn, holiday.isChecked,
                        if (same) old?.noteNe else n.ifEmpty { null }, if (same) old?.noteEn else n.ifEmpty { null },
                    )
                    if (ev != null && on.year != old!!.date.year) Repo.hideEvent(a, ev)
                    Repo.putUserEvent(a, rec)
                    dialog.dismiss()
                }
            }
        }
    }
}
