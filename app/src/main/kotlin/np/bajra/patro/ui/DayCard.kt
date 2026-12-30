package np.bajra.patro.ui

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import np.bajra.patro.Prefs
import np.bajra.patro.R
import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.CalendarTable
import np.bajra.patro.cal.TithiCache
import np.bajra.patro.data.Merged
import np.bajra.patro.data.Repo
import np.bajra.patro.text.L10n
import np.bajra.patro.ui.Ui.margins

/** Full details of the selected day (today by default). Every look shows the same facts, arranged its own way. */
object DayCard {
    private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

    /** The next public holiday after today, and how much of the wait since the previous one is over. */
    class Next(val name: String, val date: BsDate, val days: String, val part: Float)

    fun next(l: L10n, merged: Merged, today: Long): Next? {
        if (!merged.table.isSupported(today)) return null
        val (date, ev) = merged.nextHoliday(merged.table.fromEpochDay(today)) ?: return null
        val days = merged.table.toEpochDay(date) - today
        var since = 0L
        while (since < 90 && merged.table.isSupported(today - since) && !merged.hasHoliday(merged.table.fromEpochDay(today - since))) since++
        return Next(l.eventName(ev.rec.nameNe, ev.rec.nameEn), date, l.relativeDay(days), since.toFloat() / (since + days))
    }

    private class Day(val a: Activity, val l: L10n, val d: BsDate, val epochDay: Long, val today: Long) {
        val merged = Repo.merged
        val wd: Int = CalendarTable.weekday(epochDay)
        val events: List<np.bajra.patro.data.MergedEvent> = merged.eventsOn(d)
        private val imported = merged.tithi[d.packed]
        val tithi: Int = imported?.value ?: TithiCache.get(epochDay)
        val tithiFrom = imported?.let { Ui.sourceLabel(l, it.from) } ?: l.calculated
        val number = l.digits(d.day)
        val rel = l.relativeDay(epochDay - today)
        val weekday: String = l.weekday(wd)
        val bs = l.bsDate(d.year, d.month, d.day)
        val ad = l.adDate(LocalDate.ofEpochDay(epochDay))
        val tithiName = l.tithi(tithi)
        val paksha = l.paksha(tithi)
        val next: Next? by lazy { DayCard.next(l, merged, today) }

        fun edit(color: Int = R.attr.accent): TextView = Ui.button(a, l.edit, color = color) { Editing.menu(a, d, epochDay) }
        fun text(s: String, size: Float, color: Int = R.attr.ink, bold: Boolean = false) = Ui.text(a, s, size, color, bold)
        fun lines(vararg v: View) = Ui.vertical(a).apply { for (x in v) addView(x) }
    }

    /** Fills [box] for a day. [hero] is a place above the grid that only some looks use. */
    fun fill(a: Activity, hero: LinearLayout?, box: LinearLayout, epochDay: Long, today: Long) {
        box.removeAllViews(); hero?.removeAllViews()
        val l = Prefs.get(a).l10n()
        val table = Repo.merged.table
        box.visibility = if (table.isSupported(epochDay)) View.VISIBLE else View.GONE
        if (!table.isSupported(epochDay)) return
        val day = Day(a, l, table.fromEpochDay(epochDay), epochDay, today)
        when (Ui.skin.look) {
            Look.CLASSIC -> classic(day, box)
            Look.BIG_DAY -> bigDay(day, hero ?: box, box)
            Look.MOON -> moon(day, box)
            Look.SEASON -> season(day, box)
            Look.GLASS -> glass(day, box)
            Look.GRUVBOX -> gruvbox(day, box)
            Look.CATPPUCCIN -> catppuccin(day, box)
            Look.MATERIAL -> material(day, box)
            Look.JADE -> jade(day, box)
            Look.RETRO -> retro(day, box)
            Look.EIGHT_BIT -> eightBit(day, box)
        }
    }

    private fun View.grow() = this to Ui.lp(0, WRAP, 1f)
    private fun LinearLayout.add(v: Pair<View, LinearLayout.LayoutParams>) = addView(v.first, v.second)

    private fun row(d: Day, main: View, vararg rest: View) = Ui.horizontal(d.a).apply { add(main.grow()); for (r in rest) addView(r) }

    private fun classic(d: Day, box: LinearLayout) {
        val card = Ui.card(d.a); box.addView(card, Ui.lp())
        card.addView(row(d, d.lines(d.text(d.rel, 13f, R.attr.accent, true), d.text(d.bs, 21f, bold = true), d.text("${d.weekday} · ${d.ad}", 14f, R.attr.ink2)), d.edit()))
        card.addView(gap(d.a, d.text("${d.tithiName}, ${d.paksha}", 15f)))
        facts(d, card)
    }

    private fun bigDay(d: Day, hero: LinearLayout, box: LinearLayout) {
        val top = Ui.horizontal(d.a)
        val n = d.text(d.number, 100f, bold = true).apply { includeFontPadding = false; letterSpacing = -.03f }
        n.setPadding(0, 0, Ui.dp(d.a, 16f), 0)
        top.addView(n)
        top.add(d.lines(d.text(d.rel, 14f, R.attr.ink2, true), d.text(d.weekday, 23f, bold = true), d.text(d.ad, 14f, R.attr.ink2), d.text("${d.tithiName}, ${d.paksha}", 14f, R.attr.ink2)).grow())
        top.addView(d.edit())
        hero.addView(top, Ui.lp().margins(d.a, l = if (hero === box) 0f else 20f, r = if (hero === box) 0f else 4f))
        facts(d, box)
    }

    private fun moon(d: Day, box: LinearLayout) {
        val card = Ui.card(d.a); box.addView(card, Ui.lp())
        val top = Ui.horizontal(d.a)
        val dark = Ui.skin.dark
        top.addView(Art.Moon(d.a, d.tithi, if (dark) 0xFFF3E9C9.toInt() else -1, if (dark) 0xFF2B3350.toInt() else 0xFF34405F.toInt()), Ui.lp(Ui.dp(d.a, 92f), Ui.dp(d.a, 92f)).margins(d.a, r = 18f))
        top.add(d.lines(d.text(d.tithiName, 23f, bold = true), d.text(d.paksha, 14f, R.attr.ink2), d.text("${d.rel}, ${d.weekday}", 15f, bold = true), d.text("${d.bs} · ${d.ad}", 13f, R.attr.ink2)).grow())
        card.addView(top)
        facts(d, card, d.edit())
    }

    private fun season(d: Day, box: LinearLayout) {
        box.addView(row(d, d.lines(d.text("${d.rel}, ${d.weekday}", 19f, bold = true), d.text("${d.bs} · ${d.ad}", 14f, R.attr.ink2), d.text("${d.tithiName}, ${d.paksha}", 14f, R.attr.ink2)), d.edit()))
        facts(d, box)
    }

    private fun glass(d: Day, box: LinearLayout) {
        val top = Ui.horizontal(d.a)
        top.addView(d.text(d.number, 56f, bold = true).apply { includeFontPadding = false; setPadding(0, 0, Ui.dp(d.a, 16f), 0) })
        top.add(d.lines(d.text("${d.rel}, ${d.weekday}", 18f, bold = true), d.text(d.ad, 14f, R.attr.ink2, true), d.text("${d.tithiName}, ${d.paksha}", 14f, R.attr.ink2, true)).grow())
        top.addView(d.edit())
        box.addView(top)
        facts(d, box)
    }

    private fun gruvbox(d: Day, box: LinearLayout) {
        // A Vim status line, edge to edge
        val bar = Ui.horizontal(d.a).apply { setBackgroundColor(Ui.color(R.attr.sel)) }
        fun part(s: String, fill: Int?, color: Int, w: Float = 0f) = bar.addView(d.text(s, 13f, color, true).apply {
            val p = Ui.dp(d.a, 12f); setPadding(p, p / 2, p, p / 2); maxLines = 1
            if (fill != null) setBackgroundColor(Ui.color(fill)); if (w > 0) gravity = Gravity.END
        }, Ui.lp(if (w > 0) 0 else WRAP, WRAP, w))
        part(d.rel, R.attr.today, R.attr.onToday); part(d.weekday, R.attr.line, R.attr.ink); part(d.ad, null, R.attr.ink, 1f)
        box.addView(bar, Ui.lp().margins(d.a, l = -12f, r = -12f))
        box.addView(row(d, d.lines(d.text(d.bs, 20f, bold = true), d.text("${d.tithiName}, ${d.paksha}", 15f, R.attr.accent)), d.edit()), Ui.lp().margins(d.a, t = 10f, l = 4f))
        facts(d, box)
    }

    private fun catppuccin(d: Day, box: LinearLayout) {
        box.addView(Art.Cat(d.a), Ui.lp(Ui.dp(d.a, 92f), Ui.dp(d.a, 36f)).margins(d.a, r = 26f).apply { gravity = Gravity.END })
        val card = Ui.vertical(d.a, 16f).apply { background = Ui.rounded(d.a, 22f, R.attr.surface).apply { setStroke(Ui.dp(d.a, 2f), Ui.color(R.attr.accent)) } }
        box.addView(card, Ui.lp())
        val head = Ui.horizontal(d.a)
        head.addView(d.text(d.number, 42f, R.attr.accent, true).apply { includeFontPadding = false; setPadding(0, 0, Ui.dp(d.a, 12f), 0) })
        head.add(d.lines(d.text("${d.rel}, ${d.weekday}", 18f, bold = true), d.text(d.bs, 13f, R.attr.ink2)).grow())
        head.addView(d.edit())
        card.addView(head)
        val dark = Ui.skin.dark
        fun pill(s: String, mark: View, fill: Int) = Ui.horizontal(d.a).apply {
            background = Ui.rounded(d.a, 16f, R.attr.line)
            val m = android.widget.FrameLayout(d.a).apply { background = Ui.solid(d.a, 16f, fill); addView(mark, android.widget.FrameLayout.LayoutParams(Ui.dp(d.a, 16f), Ui.dp(d.a, 16f), Gravity.CENTER)) }
            addView(m, Ui.lp(Ui.dp(d.a, 32f), Ui.dp(d.a, 32f)))
            addView(d.text(s, 13f, bold = true).apply { setPadding(Ui.dp(d.a, 8f), 0, Ui.dp(d.a, 12f), 0); maxLines = 1 })
        }
        val on = if (dark) 0xFF11111B.toInt() else -1
        val pills = Flow(d.a, Ui.dp(d.a, 8f))
        pills.addView(pill("${d.tithiName}, ${d.paksha}", Art.Moon(d.a, d.tithi, on, null), if (dark) 0xFF94E2D5.toInt() else 0xFF179299.toInt()))
        pills.addView(pill(d.ad, d.text(d.l.s("ई", "AD"), 10f, bold = true).apply { setTextColor(on); gravity = Gravity.CENTER; includeFontPadding = false }, if (dark) 0xFF89B4FA.toInt() else 0xFF1E66F5.toInt()))
        card.addView(pills, Ui.lp().margins(d.a, t = 8f))
        facts(d, card)
    }

    private fun material(d: Day, box: LinearLayout) {
        fun tile(fill: Int) = Ui.vertical(d.a, 16f).apply { background = Ui.rounded(d.a, 26f, fill) }
        val main = tile(R.attr.box1)
        val head = Ui.horizontal(d.a)
        head.addView(Art.Cookie(d.a, d.number), Ui.lp(Ui.dp(d.a, 92f), Ui.dp(d.a, 92f)).margins(d.a, r = 14f))
        head.add(d.lines(d.text("${d.rel}, ${d.weekday}", 18f, R.attr.onBox1, true), d.text(d.bs, 14f, R.attr.onBox1), d.text(d.ad, 14f, R.attr.onBox1)).grow())
        head.addView(d.edit(R.attr.onBox1))
        main.addView(head)
        box.addView(main, Ui.lp())
        val pair = LinearLayout(d.a)
        val full = LinearLayout.LayoutParams.MATCH_PARENT
        pair.addView(tile(R.attr.box3).apply {
            addView(Art.Moon(d.a, d.tithi, Ui.color(R.attr.onBox3), null), Ui.lp(Ui.dp(d.a, 30f), Ui.dp(d.a, 30f)).margins(d.a, b = 6f))
            addView(d.text(d.tithiName, 17f, R.attr.onBox3, true)); addView(d.text(d.paksha, 13f, R.attr.onBox3))
        }, Ui.lp(0, full, 1f))
        d.next?.let { n ->
            pair.addView(tile(R.attr.box2).apply {
                addView(d.text(d.l.nextHoliday, 13f, R.attr.onBox2)); addView(d.text(n.name, 16f, R.attr.onBox2, true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
                addView(d.text(n.days, 13f, R.attr.onBox2))
            }, Ui.lp(0, full, 1f).margins(d.a, l = 8f))
        }
        box.addView(pair, Ui.lp().margins(d.a, t = 8f))
        val card = tile(R.attr.surface)
        facts(d, card, showNext = false)
        box.addView(card, Ui.lp().margins(d.a, t = 8f))
    }

    private fun pane(d: Day, label: String, right: String?, line: Int, color: Int) = Ui.vertical(d.a).apply {
        background = Art.Pane(d.a, label, right, Ui.color(line), Ui.color(color))
        setPadding(Ui.dp(d.a, 16f), Ui.dp(d.a, 26f), Ui.dp(d.a, 12f), Ui.dp(d.a, 12f))
    }

    private fun jade(d: Day, box: LinearLayout) {
        val main = pane(d, d.rel, d.number, R.attr.line, R.attr.accent)
        for ((k, v) in arrayOf(d.l.s("बार", "Day") to d.weekday, d.l.bs to d.bs, d.l.ad to d.ad, d.l.tithiLabel to "${d.tithiName}, ${d.paksha}")) {
            main.addView(Ui.horizontal(d.a).apply { addView(d.text(k, 15f, R.attr.ink2), Ui.lp(Ui.dp(d.a, 64f))); add(d.text(v, 15f, bold = true).grow()) }, Ui.lp().margins(d.a, b = 3f))
        }
        facts(d, main, d.edit(), showNext = false)
        box.addView(main, Ui.lp())
        d.next?.let { n ->
            val p = pane(d, d.l.nextHoliday, null, R.attr.line, R.attr.ink2)
            p.addView(row(d, d.text(n.name, 15f, bold = true), d.text(n.days, 14f, R.attr.ink2)))
            p.addView(Art.Blocks(d.a, n.part, Ui.color(R.attr.accent), Ui.color(R.attr.line)), Ui.lp(h = Ui.dp(d.a, 9f)).margins(d.a, t = 8f, b = 2f, r = 4f))
            box.addView(p, Ui.lp().margins(d.a, t = 6f))
        }
    }

    private fun retro(d: Day, box: LinearLayout) {
        val flaps = LinearLayout(d.a)
        flaps.contentDescription = "${d.bs}, ${d.weekday}, ${d.ad}"
        flaps.addView(Art.Flap(d.a, d.number, null), Ui.lp(Ui.dp(d.a, 112f), Ui.dp(d.a, 100f)).margins(d.a, r = 8f))
        flaps.addView(Art.Flap(d.a, d.weekday, d.ad), Ui.lp(0, Ui.dp(d.a, 100f), 1f))
        box.addView(flaps, Ui.lp())
        box.addView(row(d, d.text("${d.rel}, ${d.tithiName}, ${d.paksha}", 15f, R.attr.ink2, true), d.edit()), Ui.lp().margins(d.a, t = 4f, l = 4f))
        facts(d, box)
    }

    private fun eightBit(d: Day, box: LinearLayout) {
        val card = Ui.card(d.a)
        card.addView(row(d, d.text("${d.number} ${d.weekday}", 20f), d.edit()))
        card.addView(d.text("${d.rel} - ${d.ad}", 14f, R.attr.ink2)); card.addView(d.text("${d.tithiName} - ${d.paksha}", 14f, R.attr.ink2))
        facts(d, card, showNext = false)
        box.addView(card, Ui.lp())
        d.next?.let { n ->
            box.addView(row(d, d.text(n.name, 14f), d.text(n.days, 14f, R.attr.ink2)), Ui.lp().margins(d.a, t = 14f, b = 6f))
            val p = Ui.dp(d.a, 7f)
            box.addView(Art.Blocks(d.a, n.part, if (Ui.skin.dark) 0xFF5CE65C.toInt() else Ui.color(R.attr.ink2), if (Ui.skin.dark) 0xFF3A3570.toInt() else 0xFFA3B75C.toInt()).apply {
                background = Art.PixelBox(Ui.color(R.attr.surface), Ui.color(R.attr.line), Ui.dp(d.a, 3f)); setPadding(p, p, p, p)
            }, Ui.lp(h = Ui.dp(d.a, 26f)))
        }
    }

    /** The lines all looks share: where the tithi comes from, events with their details, next holiday, notes. */
    private fun facts(d: Day, box: LinearLayout, edit: TextView? = null, showNext: Boolean = true) {
        val a = d.a; val l = d.l
        for (ev in d.events) {
            val name = l.eventName(ev.rec.nameNe, ev.rec.nameEn)
            box.addView(gap(a, d.text(if (ev.rec.holiday) "$name · ${l.holiday}" else name, 15f, if (ev.rec.holiday) R.attr.holiday else R.attr.ink, true)))
            val other = if (l.nepali) ev.rec.nameEn else ev.rec.nameNe
            if (other.isNotEmpty() && other != name) box.addView(d.text(other, 13f, R.attr.ink2))
            l.note(ev.rec.noteNe, ev.rec.noteEn)?.let { box.addView(d.text(it, 13f, R.attr.ink2)) }
            box.addView(d.text("${l.source}: ${Ui.sourceLabel(l, ev.from)}", 12f, R.attr.ink2))
        }
        if (Prefs.get(a).isWeekend(d.wd) && d.events.none { it.rec.holiday }) box.addView(gap(a, d.text(l.holiday, 14f, R.attr.holiday, true)))
        if (showNext && d.epochDay == d.today) d.next?.let { box.addView(gap(a, d.text("${l.nextHoliday}: ${it.name}, ${it.days}", 14f))) }
        if (d.merged.table.isProvisional(d.d.year)) box.addView(gap(a, d.text(l.provisionalLong, 12f, R.attr.ink2)))
        val from = d.text("${l.tithiLabel} · ${d.tithiFrom}", 12f, R.attr.ink2)
        if (edit == null) box.addView(gap(a, from)) else box.addView(row(d, from, edit))
    }

    private fun gap(a: Activity, v: View) = v.apply { setPadding(0, Ui.dp(a, 10f), 0, 0) }

    /** Places children side by side and wraps to a new line when one doesn't fit. */
    private class Flow(ctx: android.content.Context, private val gap: Int) : android.view.ViewGroup(ctx) {
        override fun onMeasure(ws: Int, hs: Int) {
            val w = MeasureSpec.getSize(ws)
            setMeasuredDimension(w, place(w, false))
        }
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { place(r - l, true) }
        private fun place(w: Int, apply: Boolean): Int {
            var x = 0; var y = 0; var line = 0
            for (i in 0 until childCount) {
                val c = getChildAt(i)
                if (!apply) c.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED)
                if (x > 0 && x + c.measuredWidth > w) { x = 0; y += line + gap; line = 0 }
                if (apply) c.layout(x, y, x + c.measuredWidth, y + c.measuredHeight)
                x += c.measuredWidth + gap; line = maxOf(line, c.measuredHeight)
            }
            return y + line
        }
    }
}
