package np.bajra.patro

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.CalendarTable
import np.bajra.patro.data.Repo
import np.bajra.patro.text.L10n
import np.bajra.patro.ui.DayDetails
import np.bajra.patro.ui.GoToDate
import np.bajra.patro.ui.MonthModel
import np.bajra.patro.ui.MonthView
import np.bajra.patro.ui.Ui
import java.time.LocalDate

class MainActivity : Activity(), MonthView.Listener {

    private lateinit var prefs: Prefs
    private lateinit var l: L10n
    private var year = 0
    private var month = 0
    private var todayEpoch = 0L
    private var weekendMask = 0

    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var monthView: MonthView
    private lateinit var eventList: LinearLayout
    private lateinit var todayBtn: TextView
    private lateinit var prevBtn: TextView
    private lateinit var nextBtn: TextView
    private lateinit var menuBtn: TextView

    private val dataListener = Runnable { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs.get(this)
        l = prefs.l10n()
        todayEpoch = LocalDate.now().toEpochDay()
        weekendMask = prefs.weekendMask

        val table = Repo.merged.table
        if (savedInstanceState != null) {
            year = savedInstanceState.getInt("y"); month = savedInstanceState.getInt("m")
        } else {
            val e = todayEpoch.coerceIn(table.firstSupportedEpochDay, table.lastSupportedEpochDay)
            val d = table.fromEpochDay(e)
            year = d.year; month = d.month
        }
        buildUi()
        render()

        Repo.addListener(dataListener)
        Repo.load(this) { render() }
    }

    override fun onStart() {
        super.onStart()
        // Every time the app comes to the foreground (not only on creation), so a swiped-away
        // notification returns. Posted so it never delays the first frame.
        window.decorView.post { App.onAppOpen(this) }
    }

    override fun onDestroy() {
        Repo.removeListener(dataListener)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        val newL = prefs.l10n()
        val now = LocalDate.now().toEpochDay()
        if (newL !== l || now != todayEpoch || prefs.weekendMask != weekendMask) {
            l = newL; todayEpoch = now; weekendMask = prefs.weekendMask
            refreshStaticLabels()
            render()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("y", year); outState.putInt("m", month)
    }

    private fun buildUi() {
        val root = Ui.vertical(this)
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = if (android.os.Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { intArrayOf(it.left, it.top, it.right, it.bottom) }
            } else {
                @Suppress("DEPRECATION") intArrayOf(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            v.setPadding(bars[0], bars[1], bars[2], bars[3])
            insets
        }

        val bar = Ui.horizontal(this)
        val pad = Ui.dp(this, 4f)
        bar.setPadding(pad, pad, pad, 0)
        prevBtn = Ui.button(this, "‹") { changeMonth(-1) }.apply { textSize = 26f }
        nextBtn = Ui.button(this, "›") { changeMonth(1) }.apply { textSize = 26f }
        val titles = Ui.vertical(this).apply { gravity = Gravity.CENTER_HORIZONTAL }
        title = Ui.text(this, "", 21f, bold = true).apply { gravity = Gravity.CENTER }
        subtitle = Ui.text(this, "", 13f, R.color.text_secondary).apply { gravity = Gravity.CENTER }
        titles.addView(title); titles.addView(subtitle)
        titles.setOnClickListener { GoToDate.show(this, year, month) { jumpTo(it) } }
        todayBtn = Ui.button(this, l.today) { goToday() }
        menuBtn = Ui.button(this, "⋮") { showMenu(it) }.apply { textSize = 22f }
        bar.addView(prevBtn)
        bar.addView(titles, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(nextBtn)
        bar.addView(todayBtn)
        bar.addView(menuBtn)
        root.addView(bar)

        monthView = MonthView(this)
        monthView.listener = this
        root.addView(monthView, Ui.lp())

        eventList = Ui.vertical(this, 12f)
        val scroll = ScrollView(this)
        scroll.addView(eventList)
        root.addView(scroll, Ui.lp(h = 0, weight = 1f))
        setContentView(root)
        refreshStaticLabels()
    }

    private fun refreshStaticLabels() {
        todayBtn.text = l.today
        menuBtn.contentDescription = l.s("मेनु", "Menu")
        prevBtn.contentDescription = if (l.nepali) "अघिल्लो महिना" else "Previous month"
        nextBtn.contentDescription = if (l.nepali) "अर्को महिना" else "Next month"
    }

    private fun render() {
        val merged = Repo.merged
        val table = merged.table
        if (!table.isSupportedYear(year)) { year = year.coerceIn(table.firstYear, table.lastYear) }
        val model = MonthModel(year, month, merged, l, todayEpoch) { prefs.isWeekend(it) }
        monthView.setModel(model, l) { prefs.isWeekend(it) }
        title.text = if (model.provisional) "${model.title} · ${l.provisional}" else model.title
        title.contentDescription = if (model.provisional) "${model.title}. ${l.provisionalLong}" else model.title
        subtitle.text = model.subtitle
        prevBtn.isEnabled = !(year == table.firstYear && month == 1)
        nextBtn.isEnabled = !(year == table.lastYear && month == 12)
        prevBtn.alpha = if (prevBtn.isEnabled) 1f else 0.3f
        nextBtn.alpha = if (nextBtn.isEnabled) 1f else 0.3f

        eventList.removeAllViews()
        var any = false
        if (model.provisional) {
            eventList.addView(Ui.text(this, l.provisionalLong, 12f, R.color.text_secondary).apply { setPadding(0, 0, 0, Ui.dp(this@MainActivity, 8f)) })
        }
        for (i in 0 until model.days) {
            val d = BsDate(year, month, i + 1)
            val evs = merged.eventsOn(d)
            if (evs.isEmpty()) continue
            any = true
            val e = model.epochDayOf(i)
            val dayLabel = "${l.digits(i + 1)} ${l.weekdayShort(CalendarTable.weekday(e))}"
            for (ev in evs) {
                val row = Ui.horizontal(this)
                row.setPadding(0, Ui.dp(this, 6f), 0, Ui.dp(this, 6f))
                val color = if (ev.rec.holiday) R.color.holiday else R.color.text
                row.addView(Ui.text(this, dayLabel, 14f, color, bold = true), Ui.lp(Ui.dp(this, 76f)))
                val name = l.eventName(ev.rec.nameNe, ev.rec.nameEn) + (l.note(ev.rec.noteNe, ev.rec.noteEn)?.let { "  ·  $it" } ?: "")
                row.addView(Ui.text(this, name, 14f, color), Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.setOnClickListener { onDayTapped(e) }
                eventList.addView(row)
            }
        }
        if (!any) eventList.addView(Ui.text(this, l.noEvents, 14f, R.color.text_secondary))
    }

    private fun changeMonth(delta: Int) {
        val table = Repo.merged.table
        var y = year
        var m = month + delta
        if (m < 1) { m = 12; y-- } else if (m > 12) { m = 1; y++ }
        if (!table.isSupportedYear(y)) return
        val w = monthView.width.toFloat().coerceAtLeast(1f)
        monthView.animate().translationX(if (delta > 0) -w / 4 else w / 4).alpha(0f).setDuration(90).withEndAction {
            year = y; month = m
            render()
            monthView.translationX = if (delta > 0) w / 4 else -w / 4
            monthView.animate().translationX(0f).alpha(1f).setDuration(120).start()
        }.start()
    }

    private fun goToday() {
        val table = Repo.merged.table
        todayEpoch = LocalDate.now().toEpochDay()
        if (!table.isSupported(todayEpoch)) { android.widget.Toast.makeText(this, l.outOfRange, android.widget.Toast.LENGTH_SHORT).show(); return }
        val d = table.fromEpochDay(todayEpoch)
        year = d.year; month = d.month
        render()
    }

    private fun jumpTo(d: BsDate) {
        year = d.year; month = d.month
        render()
        DayDetails.show(this, Repo.merged.table.toEpochDay(d))
    }

    private fun showMenu(anchor: View) {
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, l.goTo)
        pm.menu.add(0, 2, 1, l.settings)
        pm.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> GoToDate.show(this, year, month) { d -> jumpTo(d) }
                2 -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            true
        }
        pm.show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == App.REQ_NOTIF) np.bajra.patro.notify.Tray.refreshAsync(this, np.bajra.patro.notify.Tray.Reason.APP_OPEN)
    }

    override fun onDayTapped(epochDay: Long) = DayDetails.show(this, epochDay)

    override fun onSwipe(forward: Boolean) = changeMonth(if (forward) 1 else -1)
}
