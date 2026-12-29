package np.bajra.patro

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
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
import np.bajra.patro.ui.DayCard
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
    private var firstFrameDone = false

    /** The day shown in the card. */
    private var selectedEpoch = 0L

    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var monthView: MonthView
    private lateinit var eventList: LinearLayout
    private lateinit var dayCard: LinearLayout
    private lateinit var scroll: ScrollView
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
        selectedEpoch = savedInstanceState?.getLong("sel", todayEpoch) ?: todayEpoch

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
        Repo.load(this)
        // The first frame is the grid and the day card; events and the list below follow right after.
        window.decorView.post {
            firstFrameDone = true
            Repo.load(this) { if (!isDestroyed) render() }
        }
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
            if (selectedEpoch == todayEpoch) selectedEpoch = now // follow "today" over midnight
            l = newL; todayEpoch = now; weekendMask = prefs.weekendMask
            refreshStaticLabels()
            render()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("y", year); outState.putInt("m", month)
        if (selectedEpoch != todayEpoch) outState.putLong("sel", selectedEpoch)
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
        dayCard = DayCard.create(this)
        eventList = Ui.vertical(this)
        val below = Ui.vertical(this, 12f)
        below.addView(dayCard, Ui.lp())
        below.addView(eventList, Ui.lp())
        scroll = ScrollView(this)
        scroll.addView(below)
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            // Side by side; the grid scrolls on its own if the screen is too short for its rows.
            val columns = LinearLayout(this)
            val full = LinearLayout.LayoutParams.MATCH_PARENT
            columns.addView(ScrollView(this).apply { addView(monthView) }, Ui.lp(0, full, 1.3f))
            columns.addView(scroll, Ui.lp(0, full, 1f))
            root.addView(columns, Ui.lp(h = 0, weight = 1f))
        } else {
            root.addView(monthView, Ui.lp())
            root.addView(scroll, Ui.lp(h = 0, weight = 1f))
        }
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

        renderDay()
        if (firstFrameDone) renderEvents(model)
    }

    /** The selected day: outline in the grid (if visible) and the card below it. */
    private fun renderDay() {
        val first = Repo.merged.table.monthStartEpochDay(year, month)
        val i = selectedEpoch - first
        monthView.select(if (i in 0 until Repo.merged.table.daysInMonth(year, month)) i.toInt() else -1)
        DayCard.fill(this, dayCard, selectedEpoch, todayEpoch)
    }

    private fun renderEvents(model: MonthModel) {
        eventList.removeAllViews()
        eventList.addView(Ui.text(this, l.eventsIn(month), 14f, R.color.text_secondary, bold = true).apply {
            setPadding(0, Ui.dp(this@MainActivity, 16f), 0, Ui.dp(this@MainActivity, 4f))
        })
        var any = false
        for (i in 0 until model.days) {
            val evs = Repo.merged.eventsOn(BsDate(year, month, i + 1))
            if (evs.isEmpty()) continue
            any = true
            val e = model.epochDayOf(i)
            val holiday = model.holiday[i]
            val color = if (holiday) R.color.holiday else R.color.accent
            val row = Ui.horizontal(this)
            row.setPadding(0, Ui.dp(this, 5f), 0, Ui.dp(this, 5f))

            val badge = Ui.vertical(this, 4f).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(getColor(if (holiday) R.color.holiday_bg else R.color.event_bg))
                    cornerRadius = Ui.dp(this@MainActivity, 10f).toFloat()
                }
            }
            badge.addView(Ui.text(this, model.bsText[i], 17f, color, bold = true).apply { gravity = Gravity.CENTER })
            badge.addView(Ui.text(this, l.weekdayShort(CalendarTable.weekday(e)), 11f, color).apply { gravity = Gravity.CENTER })
            row.addView(badge, Ui.lp(Ui.dp(this, 48f)))

            val names = Ui.vertical(this)
            names.setPadding(Ui.dp(this, 12f), 0, 0, 0)
            for (ev in evs) {
                names.addView(Ui.text(this, l.eventName(ev.rec.nameNe, ev.rec.nameEn), 15f, if (ev.rec.holiday) R.color.holiday else R.color.text))
                l.note(ev.rec.noteNe, ev.rec.noteEn)?.let { names.addView(Ui.text(this, it, 12f, R.color.text_secondary)) }
            }
            row.addView(names, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (e < todayEpoch) row.alpha = 0.65f
            row.setOnClickListener { onDayTapped(e) }
            eventList.addView(row)
        }
        if (!any) eventList.addView(Ui.text(this, l.noEvents, 14f, R.color.text_secondary))
    }

    private fun changeMonth(delta: Int) = monthView.slideTo(delta)

    override fun neighbour(delta: Int): MonthModel? {
        val i = year * 12 + (month - 1) + delta
        if (!Repo.merged.table.isSupportedYear(i / 12)) return null
        return MonthModel(i / 12, i % 12 + 1, Repo.merged, l, todayEpoch) { prefs.isWeekend(it) }
    }

    override fun onMonthSettled(delta: Int) {
        val i = year * 12 + (month - 1) + delta
        year = i / 12; month = i % 12 + 1
        selectedEpoch = todayEpoch
        render()
    }

    private fun goToday() {
        val table = Repo.merged.table
        todayEpoch = LocalDate.now().toEpochDay()
        if (!table.isSupported(todayEpoch)) { android.widget.Toast.makeText(this, l.outOfRange, android.widget.Toast.LENGTH_SHORT).show(); return }
        val d = table.fromEpochDay(todayEpoch)
        year = d.year; month = d.month
        selectedEpoch = todayEpoch
        render()
        scroll.scrollTo(0, 0)
    }

    private fun jumpTo(d: BsDate) {
        year = d.year; month = d.month
        selectedEpoch = Repo.merged.table.toEpochDay(d)
        render()
        scroll.scrollTo(0, 0)
    }

    private fun showMenu(anchor: View) {
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, l.goTo)
        pm.menu.add(0, 2, 1, l.settings)
        pm.menu.add(0, 3, 2, l.s("अद्यावधिक", "Updates"))
        pm.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> GoToDate.show(this, year, month) { d -> jumpTo(d) }
                2 -> startActivity(Intent(this, SettingsActivity::class.java))
                3 -> startActivity(SettingsActivity.updatesIntent(this))
            }
            true
        }
        pm.show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == App.REQ_NOTIF) np.bajra.patro.notify.Tray.refreshAsync(this, np.bajra.patro.notify.Tray.Reason.APP_OPEN)
    }

    override fun onDayTapped(epochDay: Long) {
        selectedEpoch = epochDay
        renderDay()
        scroll.smoothScrollTo(0, 0)
    }
}
