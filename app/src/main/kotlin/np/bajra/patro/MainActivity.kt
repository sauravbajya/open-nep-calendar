package np.bajra.patro

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import np.bajra.patro.cal.BsDate
import np.bajra.patro.cal.CalendarTable
import np.bajra.patro.data.Repo
import np.bajra.patro.text.L10n
import np.bajra.patro.ui.Art
import np.bajra.patro.ui.CellArt
import np.bajra.patro.ui.DayCard
import np.bajra.patro.ui.GoToDate
import np.bajra.patro.ui.Look
import np.bajra.patro.ui.MonthModel
import np.bajra.patro.ui.MonthView
import np.bajra.patro.ui.Skin
import np.bajra.patro.ui.Ui
import np.bajra.patro.ui.Ui.filled
import np.bajra.patro.ui.Ui.margins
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
    private var hero: LinearLayout? = null
    private var season: TextView? = null
    private var seasonBlock: Art.SeasonBlock? = null
    private lateinit var skinKey: String
    private lateinit var scroll: ScrollView
    private lateinit var todayBtn: TextView
    private lateinit var prevBtn: View
    private lateinit var nextBtn: View
    private lateinit var menuBtn: View

    private val dataListener = Runnable { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        Skin.apply(this)
        super.onCreate(savedInstanceState)
        Skin.edgeToEdge(this)
        skinKey = Skin.key(this)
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
        if (Skin.key(this) != skinKey) { recreate(); return } // the theme was changed in Settings, or it got dark
        watchDaylight()
        val newL = prefs.l10n()
        val now = LocalDate.now().toEpochDay()
        if (newL !== l || now != todayEpoch || prefs.weekendMask != weekendMask) {
            if (selectedEpoch == todayEpoch) selectedEpoch = now // follow "today" over midnight
            l = newL; todayEpoch = now; weekendMask = prefs.weekendMask
            refreshStaticLabels()
            render()
        }
    }

    override fun onPause() {
        window.decorView.removeCallbacks(daylight)
        super.onPause()
    }

    /** Auto mode: changes the theme when morning or evening comes while the calendar is open. */
    private val daylight = Runnable {
        if (Skin.key(this) == skinKey) watchDaylight()
        else if (hasWindowFocus()) recreate() // with a dialog open it waits for the next onResume
    }

    private fun watchDaylight() {
        window.decorView.removeCallbacks(daylight)
        if (prefs.themeMode != Prefs.MODE_AUTO) return
        val now = java.time.ZonedDateTime.now()
        window.decorView.postDelayed(daylight, np.bajra.patro.ui.Daylight.next(now) - now.toInstant().toEpochMilli() + 500)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("y", year); outState.putInt("m", month)
        if (selectedEpoch != todayEpoch) outState.putLong("sel", selectedEpoch)
    }

    private fun buildUi() {
        val look = Ui.skin.look
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val tall = !landscape && resources.configuration.screenHeightDp >= 600
        val onSeason = look == Look.SEASON
        val pixel = look == Look.EIGHT_BIT
        val ink = if (onSeason) -1 else if (look == Look.CLASSIC) Ui.color(R.attr.accent) else if (pixel) (if (Ui.skin.dark) -1 else Ui.color(R.attr.surface)) else Ui.color(R.attr.ink)

        prevBtn = Ui.icon(this, if (pixel) R.drawable.ic_px_prev else R.drawable.ic_prev, ink) { changeMonth(-1) }
        nextBtn = Ui.icon(this, if (pixel) R.drawable.ic_px_next else R.drawable.ic_next, ink) { changeMonth(1) }
        menuBtn = Ui.icon(this, if (pixel) R.drawable.ic_px_menu else R.drawable.ic_menu, ink) { showMenu(it) }
        todayBtn = Ui.button(this, l.today) { goToday() }
        title = Ui.text(this, "", 21f, bold = true)
        subtitle = Ui.text(this, "", 13f, R.attr.ink2)
        val titles = Ui.vertical(this)
        titles.addView(title); titles.addView(subtitle)
        titles.setOnClickListener { GoToDate.show(this, year, month) { jumpTo(it) } }

        monthView = MonthView(this)
        monthView.listener = this
        dayCard = Ui.vertical(this).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        eventList = Ui.vertical(this)
        val below = Ui.vertical(this, 12f)
        below.addView(dayCard, Ui.lp())
        below.addView(eventList, Ui.lp())
        scroll = ScrollView(this)
        scroll.addView(below)
        // Room for the shadows of the cards
        below.clipToPadding = false; below.clipChildren = false; dayCard.clipChildren = false; eventList.clipChildren = false

        val root = Ui.vertical(this)
        val header = header(look, titles, tall)
        // The coloured or painted headers reach up behind the status bar.
        val top: View = if (onSeason || (pixel && tall)) header else root
        val topPad = top.paddingTop
        val topLeft = top.paddingLeft
        var seasonGrid: View? = null // in landscape its colour runs on beside the camera cutout
        val frame = FrameLayout(this)
        frame.setOnApplyWindowInsetsListener { _, insets ->
            val b = Ui.bars(insets)
            val wide = seasonGrid
            root.setPadding(if (wide == null) b[0] else 0, if (top === root) b[1] else 0, b[2], b[3])
            wide?.setPadding(b[0], 0, 0, 0)
            if (top !== root) top.setPadding(topLeft + if (wide == null) 0 else b[0], topPad + b[1], top.paddingRight, top.paddingBottom)
            insets
        }

        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val side = if (onSeason) 8f else 12f
        val grid: View = when (look) {
            Look.SEASON -> monthView
            Look.JADE -> FrameLayout(this).apply {
                background = Art.Pane(context, "", null, Ui.color(R.attr.accent), 0)
                elevation = Ui.lift(context, 5f)
                setPadding(Ui.dp(context, 6f), Ui.dp(context, 18f), Ui.dp(context, 6f), Ui.dp(context, 6f)); addView(monthView)
            }
            else -> FrameLayout(this).apply {
                val p = Ui.dp(context, if (pixel || look == Look.CLASSIC || look == Look.GRUVBOX) 3f else 6f)
                setPadding(p, p, p, p); Ui.raise(this); addView(monthView)
            }
        }

        if (landscape) {
            root.addView(header, Ui.lp())
            // Side by side; the grid scrolls on its own if the screen is too short for its rows.
            val columns = LinearLayout(this)
            val gridScroll = ScrollView(this).apply { addView(grid) }
            if (onSeason) { gridScroll.setBackgroundColor(seasonGridColor()); seasonGrid = gridScroll }
            else { gridScroll.setPadding(Ui.dp(this, side), Ui.dp(this, 4f), Ui.dp(this, 6f), Ui.dp(this, 12f)); gridScroll.clipToPadding = false }
            columns.addView(gridScroll, Ui.lp(0, match, 1.3f))
            columns.addView(scroll, Ui.lp(0, match, 1f))
            root.addView(columns, Ui.lp(h = 0, weight = 1f))
        } else {
            if (onSeason) (header as LinearLayout).addView(grid, Ui.lp().margins(this, b = 10f))
            root.addView(header, Ui.lp())
            if (look == Look.BIG_DAY && tall) hero = Ui.vertical(this).also { root.addView(it, Ui.lp()) }
            if (!onSeason) root.addView(grid, Ui.lp().margins(this, l = side, t = 6f, r = side))
            root.addView(scroll, Ui.lp(h = 0, weight = 1f))
        }
        frame.addView(root, FrameLayout.LayoutParams(match, match))
        setContentView(frame)
        refreshStaticLabels()
    }

    /** The colour of the six seasons of the Nepali year, two months each. */
    private fun seasonColor(): Int {
        val light = longArrayOf(0xFF3D5A1E, 0xFF8A3F12, 0xFF1D5E4A, 0xFF7A3B14, 0xFF0E4A5A, 0xFF4B3577)
        val c = light[SEASON_OF[month - 1]].toInt()
        return if (Ui.skin.dark) CellArt.mix(c, 0xFF000000.toInt(), .32f) else c
    }

    /** In landscape the grid continues the lower edge of the header. */
    private fun seasonGridColor() = if (Ui.skin.depth) CellArt.mix(seasonColor(), 0xFF000000.toInt(), .22f) else seasonColor()

    private fun seasonName() = arrayOf("वसन्त" to "Spring", "ग्रीष्म" to "Summer", "वर्षा" to "Monsoon", "शरद्" to "Autumn", "हेमन्त" to "Pre-winter", "शिशिर" to "Winter")
        .let { it[SEASON_OF[month - 1]] }.let { l.s("${it.first} ऋतु", it.second) }

    /** Title, today and month buttons, arranged for the look. */
    private fun header(look: Look, titles: LinearLayout, tall: Boolean): View {
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val bar = Ui.horizontal(this)
        fun size(sp: Float) = title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.skin.size(sp))
        when (look) {
            Look.CLASSIC -> {
                val pad = Ui.dp(this, 4f); bar.setPadding(pad, pad, pad, 0)
                title.gravity = Gravity.CENTER; subtitle.gravity = Gravity.CENTER
                bar.addView(prevBtn); bar.addView(titles, Ui.lp(0, wrap, 1f)); bar.addView(nextBtn); bar.addView(todayBtn); bar.addView(menuBtn)
                return bar
            }
            Look.MATERIAL -> {
                size(25f)
                bar.setPadding(Ui.dp(this, 20f), Ui.dp(this, 8f), Ui.dp(this, 6f), Ui.dp(this, 12f))
                bar.addView(titles, Ui.lp(0, wrap, 1f))
                val o = Ui.dp(this, 24f).toFloat(); val i = Ui.dp(this, 8f).toFloat()
                fun shape(color: Int, l: Float, r: Float) = GradientDrawable().apply { setColor(Ui.color(color)); cornerRadii = floatArrayOf(l, l, r, r, r, r, l, l) }
                prevBtn.filled(shape(R.attr.box2, o, i)); nextBtn.filled(shape(R.attr.box2, i, o)); todayBtn.filled(shape(R.attr.today, i, i))
                todayBtn.setTextColor(Ui.color(R.attr.onToday))
                for (b in arrayOf(prevBtn, nextBtn, todayBtn)) b.elevation = Ui.lift(this, 3f)
                bar.clipToPadding = false
                bar.addView(prevBtn, Ui.lp(wrap, wrap)); bar.addView(todayBtn, Ui.lp(wrap, wrap).margins(this, l = 3f, r = 3f)); bar.addView(nextBtn, Ui.lp(wrap, wrap)); bar.addView(menuBtn)
                return bar
            }
            Look.SEASON -> {
                title.typeface = resources.getFont(R.font.khand); size(if (tall) 60f else 34f)
                title.includeFontPadding = false
                title.setTextColor(-1); subtitle.setTextColor(0xFFC6DAE0.toInt()); todayBtn.setTextColor(0xFFFFC24B.toInt())
                bar.setPadding(Ui.dp(this, 18f), Ui.dp(this, 6f), Ui.dp(this, 4f), Ui.dp(this, 2f))
                val s = Ui.text(this, "", 14f, bold = true).apply { setTextColor(-1) }
                season = s
                titles.removeAllViews()
                titles.orientation = LinearLayout.HORIZONTAL; titles.gravity = Gravity.CENTER_VERTICAL
                titles.addView(title, Ui.lp(wrap))
                // Year, season and AD months: beside the name if there is room, or else on a line below.
                val beside = !tall || (l.nepali && resources.configuration.fontScale <= 1.1f)
                val about = if (beside) Ui.vertical(this) else Ui.horizontal(this)
                about.addView(s); about.addView(subtitle)
                if (beside) { about.setPadding(Ui.dp(this, 10f), 0, 0, 0); titles.addView(about, Ui.lp(0, wrap, 1f)) }
                else { about.setPadding(Ui.dp(this, 18f), 0, Ui.dp(this, 18f), Ui.dp(this, 8f)); subtitle.setPadding(Ui.dp(this, 12f), 0, 0, 0) }
                subtitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
                bar.addView(titles, Ui.lp(0, wrap, 1f)); bar.addView(todayBtn); bar.addView(prevBtn); bar.addView(nextBtn); bar.addView(menuBtn)
                return Ui.vertical(this).apply {
                    addView(bar, Ui.lp())
                    if (!beside) addView(about, Ui.lp())
                    val portrait = resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
                    background = Art.SeasonBlock(context, if (portrait) Ui.dp(context, 24f).toFloat() else 0f).also { seasonBlock = it }
                    if (portrait) elevation = Ui.lift(context, 8f)
                }
            }
            Look.RETRO -> if (tall) {
                size(42f)
                val row = Ui.horizontal(this).apply { addView(prevBtn); addView(todayBtn); addView(nextBtn) }
                return FrameLayout(this).apply {
                    background = Art.RetroSun(context)
                    val left = Ui.vertical(context).apply {
                        addView(titles.apply { setPadding(Ui.dp(context, 16f), 0, 0, 0) }); addView(row)
                    }
                    // The sun takes the right half.
                    addView(left, FrameLayout.LayoutParams(wrap, wrap, Gravity.BOTTOM).apply { bottomMargin = Ui.dp(context, 27f) })
                    addView(menuBtn, FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or Gravity.END))
                    minimumHeight = Ui.dp(context, 172f)
                    todayBtn.setTextColor(Ui.color(R.attr.ink))
                }
            }
            Look.EIGHT_BIT -> {
                bar.setBackgroundColor(if (Ui.skin.dark) 0xFF2B2670.toInt() else Ui.color(R.attr.ink))
                val on = if (Ui.skin.dark) -1 else Ui.color(R.attr.surface)
                title.setTextColor(on); subtitle.setTextColor(if (Ui.skin.dark) Ui.color(R.attr.ink2) else 0xFFC9D68A.toInt())
                todayBtn.setTextColor(if (Ui.skin.dark) Ui.color(R.attr.today) else on)
                bar.setPadding(Ui.dp(this, 14f), Ui.dp(this, 2f), Ui.dp(this, 2f), Ui.dp(this, 2f))
                bar.addView(titles, Ui.lp(0, wrap, 1f)); bar.addView(todayBtn); bar.addView(prevBtn); bar.addView(nextBtn); bar.addView(menuBtn)
                if (!tall) return bar
                // The pixel font is wide: the second line gets the full width.
                titles.removeView(subtitle)
                val block = Ui.vertical(this).apply {
                    background = bar.background; bar.background = null
                    addView(bar, Ui.lp())
                    addView(subtitle.apply { setPadding(Ui.dp(context, 14f), 0, 0, Ui.dp(context, 8f)) }, Ui.lp())
                }
                return Ui.vertical(this).apply {
                    background = Art.PixelScene(context).let { sceneAbove(it, block) }
                    setPadding(0, Ui.dp(context, 78f), 0, 0)
                    addView(block, Ui.lp())
                }
            }
            else -> Unit
        }
        // Title on the left, buttons on the right
        size(23f)
        bar.setPadding(Ui.dp(this, 20f), Ui.dp(this, 4f), Ui.dp(this, 4f), Ui.dp(this, 4f))
        if (look == Look.GRUVBOX) title.setTextColor(Ui.color(R.attr.today))
        if (look == Look.JADE) title.setTextColor(Ui.color(R.attr.ring))
        bar.addView(titles, Ui.lp(0, wrap, 1f))
        val months = Ui.horizontal(this).apply { addView(todayBtn); addView(prevBtn); addView(nextBtn) }
        if (look == Look.JADE) { months.background = Ui.rounded(this, 0f, R.attr.surface, R.attr.line); months.elevation = Ui.lift(this, 3f) }
        else Ui.raise(months, radiusDp = if (look == Look.GRUVBOX) 4f else 24f)
        bar.clipToPadding = false
        bar.addView(months, Ui.lp(wrap, wrap).margins(this, t = 4f, b = 4f)); bar.addView(menuBtn)
        return bar
    }

    /** Draws [scene] in the part of the header above [bar]. */
    private fun sceneAbove(scene: android.graphics.drawable.Drawable, bar: View) = object : Art.Simple() {
        override fun draw(canvas: android.graphics.Canvas) {
            scene.setBounds(bounds.left, bounds.top, bounds.right, bounds.bottom - bar.height)
            scene.draw(canvas)
        }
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
        season?.let { s ->
            title.text = l.bsMonth(month)
            s.text = l.digits(year) + " · " + (if (model.provisional) l.provisional else seasonName())
            seasonBlock?.color = seasonColor()
            ((monthView.parent as? View)?.takeIf { it is ScrollView })?.setBackgroundColor(seasonGridColor())
        }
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
        DayCard.fill(this, hero, dayCard, selectedEpoch, todayEpoch)
    }

    private fun renderEvents(model: MonthModel) {
        eventList.removeAllViews()
        eventList.addView(Ui.text(this, l.eventsIn(month), 14f, R.attr.ink2, bold = true).apply {
            setPadding(0, Ui.dp(this@MainActivity, 16f), 0, Ui.dp(this@MainActivity, 4f))
        })
        var any = false
        val list = Ui.card(this).apply { val p = Ui.dp(context, 12f); setPadding(p, p / 2, paddingRight - Ui.dp(context, 4f), paddingBottom - Ui.dp(context, 8f)) }
        for (i in 0 until model.days) {
            val evs = Repo.merged.eventsOn(BsDate(year, month, i + 1))
            if (evs.isEmpty()) continue
            any = true
            val e = model.epochDayOf(i)
            val holiday = model.holiday[i]
            val color = if (holiday) R.attr.holiday else R.attr.accent
            val row = Ui.horizontal(this)
            row.setPadding(0, Ui.dp(this, 5f), 0, Ui.dp(this, 5f))

            val badge = Ui.vertical(this, 4f).apply {
                gravity = Gravity.CENTER
                background = Ui.rounded(context, Ui.skin.look.radius.coerceAtMost(12f), if (holiday) R.attr.holidayBg else R.attr.eventBg)
            }
            badge.addView(Ui.text(this, model.bsText[i], 17f, color, bold = true).apply { gravity = Gravity.CENTER })
            badge.addView(Ui.text(this, l.weekdayShort(CalendarTable.weekday(e)), 11f, color).apply { gravity = Gravity.CENTER })
            row.addView(badge, Ui.lp(Ui.dp(this, 48f)))

            val names = Ui.vertical(this)
            names.setPadding(Ui.dp(this, 12f), 0, 0, 0)
            for (ev in evs) {
                names.addView(Ui.text(this, l.eventName(ev.rec.nameNe, ev.rec.nameEn), 15f, if (ev.rec.holiday) R.attr.holiday else R.attr.ink))
                l.note(ev.rec.noteNe, ev.rec.noteEn)?.let { names.addView(Ui.text(this, it, 12f, R.attr.ink2)) }
            }
            row.addView(names, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (e < todayEpoch) row.alpha = 0.65f
            row.setOnClickListener { onDayTapped(e) }
            list.addView(row)
        }
        if (any) eventList.addView(list, Ui.lp()) else eventList.addView(Ui.text(this, l.noEvents, 14f, R.attr.ink2))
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

    private companion object {
        /** BS month -> season: spring is Chaitra and Baisakh, and so on through the year. */
        val SEASON_OF = intArrayOf(0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 0)
    }
}
