package np.bajra.patro

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Toast
import android.widget.ToggleButton
import np.bajra.patro.data.RefreshJob
import np.bajra.patro.data.Repo
import np.bajra.patro.data.SourceMeta
import np.bajra.patro.data.SourceOps
import np.bajra.patro.notify.Tray
import np.bajra.patro.text.L10n
import np.bajra.patro.ui.Art
import np.bajra.patro.ui.Look
import np.bajra.patro.ui.Skin
import np.bajra.patro.ui.Ui
import np.bajra.patro.ui.Ui.margins
import np.bajra.patro.update.UpdateJob
import np.bajra.patro.update.Updater
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var l: L10n
    private lateinit var page: LinearLayout
    private lateinit var box: LinearLayout
    private lateinit var updateBox: LinearLayout
    private lateinit var scroll: ScrollView
    private var scrollToUpdates = false

    private lateinit var skinKey: String

    override fun onCreate(savedInstanceState: Bundle?) {
        Skin.apply(this)
        super.onCreate(savedInstanceState)
        skinKey = Skin.key(this)
        Skin.edgeToEdge(this)
        prefs = Prefs.get(this)
        scrollToUpdates = savedInstanceState == null && intent.getBooleanExtra(EXTRA_UPDATES, false)
        scroll = ScrollView(this)
        page = Ui.vertical(this, 16f).apply { clipToPadding = false } // room for the shadows
        scroll.addView(page)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val b = Ui.bars(insets)
            v.setPadding(b[0], b[1], b[2], b[3])
            insets
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        if (Skin.key(this) != skinKey) { recreate(); return } // light or dark has changed since
        Updater.listener = ::buildUpdates
        build()
        if (!Repo.loaded) Repo.load(this) { if (!isDestroyed) build() }
        if (scrollToUpdates) {
            scrollToUpdates = false
            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } // Updates is the last card
        }
    }

    override fun onPause() {
        Updater.listener = null
        super.onPause()
    }

    /** Starts a titled card; [box] is where the following items go. */
    private fun section(title: String) {
        page.addView(Ui.text(this, title, 14f, R.attr.accent, bold = true).apply {
            setPadding(Ui.dp(this@SettingsActivity, 4f), Ui.dp(this@SettingsActivity, 16f), 0, Ui.dp(this@SettingsActivity, 6f))
        })
        box = Ui.vertical(this, 12f).also { Ui.raise(it) }
        page.addView(box, Ui.lp())
    }

    private fun note(text: String) = box.addView(Ui.text(this, text, 13f, R.attr.ink2))

    fun build() {
        l = prefs.l10n()
        page.removeAllViews()
        page.addView(Ui.text(this, l.settings, 22f, bold = true))

        // Language
        section(if (l.nepali) "भाषा / Language" else "Language / भाषा")
        val lang = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val ne = RadioButton(this).apply { id = View.generateViewId(); text = "नेपाली" }
        val en = RadioButton(this).apply { id = View.generateViewId(); text = "English" }
        for (rb in arrayOf(ne, en)) lang.addView(rb, RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1f))
        lang.check(if (prefs.nepali) ne.id else en.id)
        lang.setOnCheckedChangeListener { _, id ->
            prefs.nepali = id == ne.id
            App.onSettingsChanged(this)
            if (Ui.skin.look == Look.EIGHT_BIT) recreate() else build() // it has one font per language
        }
        box.addView(lang)

        buildTheme()

        // Weekend
        section(if (l.nepali) "सप्ताहान्त (बिदाका दिन)" else "Weekend days")
        val days = Ui.horizontal(this)
        for (w in 0..6) {
            val chip = ToggleButton(this).apply {
                textOn = l.weekdayShort(w); textOff = l.weekdayShort(w)
                contentDescription = l.weekday(w)
                isChecked = prefs.isWeekend(w) // also applies the text
                isAllCaps = false
                textSize = 13f
                minWidth = 0; minimumWidth = 0
                setPadding(0, 0, 0, 0)
                stateListAnimator = null
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_checked), Ui.rounded(this@SettingsActivity, 10f, R.attr.accent))
                    addState(intArrayOf(), Ui.rounded(this@SettingsActivity, 10f, R.attr.surface, R.attr.line))
                }
                setTextColor(ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(Ui.color(R.attr.onAccent), Ui.color(R.attr.ink)),
                ))
            }
            chip.setOnCheckedChangeListener { _, on ->
                prefs.weekendMask = if (on) prefs.weekendMask or (1 shl w) else prefs.weekendMask and (1 shl w).inv()
            }
            days.addView(chip, Ui.lp(0, Ui.dp(this, 48f), 1f).apply { if (w > 0) marginStart = Ui.dp(this@SettingsActivity, 4f) })
        }
        box.addView(days)

        buildMore()
    }

    private fun buildTheme() {
        section(l.s("थिम", "Theme"))
        val modes = arrayOf(
            arrayOf(Prefs.MODE_SYSTEM to l.s("सिस्टम", "System"), Prefs.MODE_AUTO to l.s("अटो", "Auto")),
            arrayOf(Prefs.MODE_LIGHT to l.s("उज्यालो", "Light"), Prefs.MODE_DARK to l.s("अँध्यारो", "Dark")),
        )
        for (pair in modes) {
            val line = Ui.horizontal(this)
            for ((value, name) in pair) {
                val rb = RadioButton(this).apply { text = name; isChecked = prefs.themeMode == value }
                rb.setOnClickListener { if (prefs.themeMode != value) { prefs.themeMode = value; themeChanged() } }
                line.addView(rb, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            box.addView(line, Ui.lp())
        }
        note(l.s("अटो: बिहान ६ देखि बेलुका ६ बजेसम्म उज्यालो, राति अँध्यारो।", "Auto: light from 6 AM to 6 PM, dark at night."))
        note(l.s("हरेक थिमको उज्यालो र अँध्यारो रूप छ।", "Every theme has a light and a dark version."))

        val row = Ui.horizontal(this)
        val digits = Array(8) { l.digits(intArrayOf(14, 15, 16, 17, 29, 30, 31, 1)[it]) }
        var chosen: View? = null
        for (look in Look.entries) {
            val on = look == Ui.skin.look
            val item = Ui.vertical(this, 5f).apply {
                background = GradientDrawable().apply { cornerRadius = Ui.dp(context, 18f).toFloat(); if (on) setStroke(Ui.dp(context, 2f), Ui.color(R.attr.accent)) }
                addView(Art.Preview(context, Skin.preview(this@SettingsActivity, look), digits), Ui.lp(Ui.dp(context, 92f), Ui.dp(context, 108f)))
                addView(Ui.text(context, l.s(look.ne, look.en), 12f, if (on) R.attr.accent else R.attr.ink, bold = on).apply {
                    gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(context, 5f), 0, Ui.dp(context, 3f))
                }, Ui.lp(Ui.dp(context, 92f)))
                contentDescription = l.s(look.ne, look.en) + if (on) l.s(", छानिएको", ", selected") else ""
                isFocusable = true
                setOnClickListener { if (!on) { prefs.theme = look.id; themeChanged() } }
            }
            if (on) chosen = item
            row.addView(item, Ui.lp(LinearLayout.LayoutParams.WRAP_CONTENT).margins(this, r = 4f))
        }
        val strip = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
        box.addView(strip, Ui.lp().margins(this, t = 8f))
        strip.post { chosen?.let { strip.scrollTo(it.left - (strip.width - it.width) / 2, 0) } }
        box.addView(CheckBox(this).apply {
            text = l.s("छाया र गहिराइ", "Shadows and depth")
            isChecked = prefs.depth
            setOnClickListener { prefs.depth = isChecked; themeChanged() }
        }, Ui.lp().margins(this, t = 8f))
    }

    private fun themeChanged() {
        Skin.rememberForLaunch(this)
        np.bajra.patro.notify.Tray.refreshAsync(this, np.bajra.patro.notify.Tray.Reason.SETTINGS)
        recreate() // the month view notices when it is shown again
    }

    private fun button(label: String, onClick: () -> Unit) =
        box.addView(Ui.button(this, label, borderless = false) { onClick() }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 0) }, Ui.lp())

    private fun buildMore() {
        // Notification
        section(l.s("सूचना (नोटिफिकेसन)", "Notification"))
        box.addView(CheckBox(this).apply {
            text = l.s("आजको मिति सूचनामा देखाउनुहोस्", "Show today's date as a notification")
            isChecked = prefs.notificationEnabled
            setOnCheckedChangeListener { _, on ->
                prefs.notificationEnabled = on
                if (on && !Tray.canPost(this@SettingsActivity)) askForNotifications()
                Tray.refreshAsync(this@SettingsActivity, Tray.Reason.APP_OPEN)
                build()
            }
        })
        if (prefs.notificationEnabled) {
            box.addView(Ui.text(this, l.s("सूचनाको भाषा", "Notification language"), 14f).apply { setPadding(0, Ui.dp(this@SettingsActivity, 8f), 0, 0) })
            val group = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
            val labels = arrayOf(l.s("दुवै", "Both"), "नेपाली", "English")
            for ((value, label) in labels.withIndex()) { // index = Prefs.TRAY_ value
                val rb = RadioButton(this).apply { id = View.generateViewId(); text = label; isChecked = prefs.trayLanguage == value }
                rb.setOnClickListener {
                    prefs.trayLanguage = value
                    Tray.refreshAsync(this, Tray.Reason.SETTINGS)
                }
                group.addView(rb, RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            box.addView(group)
        }
        if (prefs.notificationEnabled && !Tray.canPost(this)) {
            note(l.s("एन्ड्रोइडले यो एपका सूचना रोकेको छ।", "Android is blocking this app's notifications."))
            button(l.s("सूचना अनुमति खोल्नुहोस्", "Open notification settings")) { openNotificationSettings() }
        }
        note(l.s(
            "Xiaomi, Oppo, Vivo र Realme फोनमा: रिस्टार्टपछि वा मध्यरातमा मिति अद्यावधिक नभए फोनको सेटिङमा Patro लाई “Autostart” अनुमति दिनुहोस् र ब्याट्री प्रतिबन्ध हटाउनुहोस्।",
            "On Xiaomi, Oppo, Vivo and Realme phones: if the date doesn't update after a restart or at midnight, allow “Autostart” for Patro in the phone's settings and remove its battery restriction.",
        ))

        // Sources
        section(l.s("डेटा स्रोत", "Data sources"))
        note(l.s(
            "माथिको स्रोतलाई प्राथमिकता दिइन्छ। तपाईंका सम्पादन सबैभन्दा माथि, एपसँगै आएको डेटा सबैभन्दा तल।",
            "Sources higher in the list win. Your edits come before all of them, built-in data after.",
        ))
        val sources = Repo.sources
        for ((i, m) in sources.withIndex()) sourceRow(i, m)
        button(l.s("URL थप्नुहोस्", "Add URL")) { addUrlDialog() }
        button(l.s("फाइलबाट थप्नुहोस्", "Add from file")) { openFile(REQ_SOURCE) }
        if (sources.any { it.url != null && it.enabled }) {
            button(l.s("सबै URL अहिले अद्यावधिक गर्नुहोस्", "Refresh all URLs now")) { working(); SourceOps.refresh(this, null, ::finished) }
        }
        box.addView(CheckBox(this).apply {
            text = l.s("महिनामा एक पटक स्वतः अद्यावधिक (Wi-Fi मा मात्र)", "Refresh monthly (unmetered networks only)")
            isChecked = prefs.autoRefresh
            setOnCheckedChangeListener { _, on -> prefs.autoRefresh = on; RefreshJob.sync(this@SettingsActivity) }
        })

        // Own edits
        section(l.s("तपाईंका सम्पादन", "Your edits"))
        button(l.s("फाइलमा निर्यात", "Export to file")) {
            start(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "patro-edits.json"), REQ_EXPORT)
        }
        button(l.s("फाइलबाट आयात", "Import from file")) { openFile(REQ_EDITS) }

        // Updates
        section(l.s("अद्यावधिक", "Updates"))
        updateBox = box
        buildUpdates()
    }

    /** Also called on its own while a check or download is running. */
    private fun buildUpdates() {
        box = updateBox
        box.removeAllViews()
        note(l.s("हालको संस्करण: ", "Installed version: ") + l.digits(Updater.installedName(this)))
        val found = Updater.available(this)
        if (found != null) {
            val mb = l.digits(String.format(Locale.ROOT, "%.1f", found.size / 1e6))
            box.addView(Ui.text(this, l.s("नयाँ संस्करण ${l.digits(found.versionName)} उपलब्ध छ ($mb MB)", "Version ${found.versionName} is available ($mb MB)"), 15f, bold = true))
        } else if (Updater.upToDate) {
            note(l.s("तपाईंसँग सबैभन्दा नयाँ संस्करण छ।", "You have the latest version."))
        }
        Updater.error?.let {
            box.addView(Ui.text(this, l.s("अद्यावधिक असफल: ", "Update failed: ") + it, 13f, R.attr.holiday))
        }
        when (Updater.state) {
            Updater.State.CHECKING -> note(l.s("जाँच हुँदैछ…", "Checking…"))
            Updater.State.DOWNLOADING -> note(l.s("डाउनलोड हुँदैछ… ", "Downloading… ") + l.digits(Updater.percent) + "%")
            Updater.State.INSTALLING -> note(l.s("इन्स्टल गर्न तयार हुँदैछ…", "Preparing to install…"))
            Updater.State.IDLE -> {
                if (found != null) button(l.s("डाउनलोड गरी इन्स्टल गर्नुहोस्", "Download and install")) { startUpdate() }
                button(l.s("अद्यावधिक जाँच्नुहोस्", "Check for updates")) { Updater.check(this) }
            }
        }
        box.addView(CheckBox(this).apply {
            text = l.s("दिनमा एक पटक स्वतः जाँच्नुहोस्", "Check automatically once a day")
            isChecked = prefs.autoUpdateCheck
            setOnCheckedChangeListener { _, on -> prefs.autoUpdateCheck = on; UpdateJob.sync(this@SettingsActivity) }
        })
        box.addView(CheckBox(this).apply {
            text = l.s("Wi-Fi मा मात्र अद्यावधिक गर्नुहोस्", "Update over Wi-Fi only")
            isChecked = prefs.updateWifiOnly
            setOnCheckedChangeListener { _, on -> prefs.updateWifiOnly = on; UpdateJob.sync(this@SettingsActivity, changed = true) }
        })
    }

    /** Asks for whatever is still missing (install permission, Wi-Fi), then downloads. */
    private fun startUpdate() {
        val release = Updater.available(this) ?: return
        val l = prefs.l10n()
        if (!packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(this)
                .setMessage(l.s("अद्यावधिक गर्न एन्ड्रोइडको सेटिङमा Patro लाई एप इन्स्टल गर्ने अनुमति दिनुहोस्।", "To update itself, Patro needs your permission to install apps. Allow it on the next screen, then come back."))
                .setPositiveButton(l.s("सेटिङ खोल्नुहोस्", "Open settings")) { _, _ ->
                    start(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")), REQ_INSTALL_PERMISSION)
                }
                .setNegativeButton(l.cancel, null).show()
        } else if (prefs.updateWifiOnly && Updater.onMeteredNetwork(this)) {
            AlertDialog.Builder(this)
                .setMessage(l.s("तपाईं Wi-Fi मा हुनुहुन्न। मोबाइल डेटा प्रयोग गरेर डाउनलोड गर्ने?", "You're not on Wi-Fi. Download using mobile data?"))
                .setPositiveButton(l.s("डाउनलोड", "Download")) { _, _ -> Updater.downloadAndInstall(this, release) }
                .setNegativeButton(l.cancel, null).show()
        } else {
            Updater.downloadAndInstall(this, release)
        }
    }

    private fun sourceRow(index: Int, m: SourceMeta) {
        val row = Ui.horizontal(this)
        row.addView(CheckBox(this).apply {
            text = m.name; isChecked = m.enabled
            setOnCheckedChangeListener { _, on -> SourceOps.setEnabled(this@SettingsActivity, m.id, on, ::finished) }
        }, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (index > 0) row.addView(Ui.button(this, "↑") { SourceOps.moveUp(this, m.id, ::finished) }.apply {
            contentDescription = l.s("माथि सार्नुहोस्: ", "Move up: ") + m.name
        })
        if (m.url != null) row.addView(Ui.button(this, "⟳") { working(); SourceOps.refresh(this, m.id, ::finished) }.apply {
            contentDescription = l.s("अद्यावधिक: ", "Refresh: ") + m.name
        })
        row.addView(Ui.button(this, "✕") {
            AlertDialog.Builder(this).setMessage(l.s("“${m.name}” हटाउने?", "Remove “${m.name}”?"))
                .setPositiveButton(l.delete) { _, _ -> SourceOps.remove(this, m.id, ::finished) }
                .setNegativeButton(l.cancel, null).show()
        }.apply { contentDescription = l.s("हटाउनुहोस्: ", "Remove: ") + m.name })
        box.addView(row)

        val updated = Instant.ofEpochMilli(m.updatedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        note(listOfNotNull(
            m.url ?: l.s("फाइल", "File"),
            l.bs + " " + m.years.joinToString(", ") { l.digits(it) },
            l.s("अद्यावधिक: ", "Updated: ") + l.adDateShort(updated),
        ).joinToString(" · "))
        m.error?.let {
            box.addView(Ui.text(this, l.s("पछिल्लो अद्यावधिक असफल, पुरानो डेटा राखिएको छ: ", "Last refresh failed, keeping the old data: ") + it, 13f, R.attr.holiday))
        }
    }

    private fun addUrlDialog() {
        val v = Ui.vertical(this, 20f)
        val url = EditText(this).apply { hint = "https://…"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI }
        val name = EditText(this).apply { hint = l.s("नाम (ऐच्छिक)", "Name (optional)"); inputType = InputType.TYPE_CLASS_TEXT }
        v.addView(url, Ui.lp()); v.addView(name, Ui.lp())
        val d = AlertDialog.Builder(this).setTitle(l.s("URL थप्नुहोस्", "Add URL")).setView(v)
            .setPositiveButton(l.save, null).setNegativeButton(l.cancel, null).show()
        val ok = d.getButton(AlertDialog.BUTTON_POSITIVE)
        ok.setOnClickListener {
            ok.isEnabled = false
            working()
            SourceOps.addUrl(this, name.text.toString(), url.text.toString()) { e ->
                if (isDestroyed) return@addUrl
                ok.isEnabled = true
                if (e == null) d.dismiss() // on failure keep what was typed
                finished(e)
            }
        }
    }

    private fun working() = Toast.makeText(this, l.s("डाउनलोड हुँदैछ…", "Downloading…"), Toast.LENGTH_SHORT).show()

    private fun finished(error: String?) {
        if (isDestroyed) return
        build()
        if (error != null) AlertDialog.Builder(this).setTitle(l.s("सकिएन", "That didn't work")).setMessage(error).setPositiveButton(l.close, null).show()
    }

    private fun openFile(req: Int) = // "*/*": many file managers don't know the JSON type
        start(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), req)

    private fun start(i: Intent, req: Int) = try {
        startActivityForResult(i, req)
    } catch (e: ActivityNotFoundException) { finished(l.s("फाइल एप भेटिएन", "No file picker found")) }

    @Deprecated("Framework API; the replacement needs AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_INSTALL_PERMISSION) { // the result code is always "canceled"
            if (packageManager.canRequestPackageInstalls()) startUpdate()
            return
        }
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_SOURCE -> SourceOps.importFile(this, uri, ::finished)
            REQ_EXPORT -> SourceOps.exportEdits(this, uri) { e ->
                if (e == null) Toast.makeText(this, l.s("निर्यात भयो", "Exported"), Toast.LENGTH_SHORT).show() else finished(e)
            }
            REQ_EDITS -> AlertDialog.Builder(this)
                .setMessage(prefs.l10n().s("यसले तपाईंका हालका सबै सम्पादन बदल्नेछ। जारी राख्ने?", "This replaces all your current edits. Continue?"))
                .setPositiveButton(prefs.l10n().s("बदल्नुहोस्", "Replace")) { _, _ -> SourceOps.importEdits(this, uri, ::finished) }
                .setNegativeButton(prefs.l10n().cancel, null).show()
        }
    }

    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && (!prefs.askedNotificationPermission || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            prefs.askedNotificationPermission = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), App.REQ_NOTIF)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        Tray.refreshAsync(this, Tray.Reason.APP_OPEN)
    }

    private fun openNotificationSettings() =
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

    companion object {
        private const val REQ_SOURCE = 1
        private const val REQ_EDITS = 2
        private const val REQ_EXPORT = 3
        private const val REQ_INSTALL_PERMISSION = 4
        private const val EXTRA_UPDATES = "updates"

        /** Opens Settings at the Updates card. */
        fun updatesIntent(ctx: Context) = Intent(ctx, SettingsActivity::class.java).putExtra(EXTRA_UPDATES, true)
    }
}
