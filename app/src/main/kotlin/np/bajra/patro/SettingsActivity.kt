package np.bajra.patro

import android.app.Activity
import android.os.Bundle
import android.view.WindowInsets
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import np.bajra.patro.text.L10n
import np.bajra.patro.ui.Ui

class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var l: L10n
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs.get(this)
        val scroll = ScrollView(this)
        box = Ui.vertical(this, 16f)
        scroll.addView(box)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(b.left, b.top, b.right, b.bottom)
            } else {
                @Suppress("DEPRECATION") v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun section(title: String) {
        box.addView(Ui.text(this, title, 14f, R.color.accent, bold = true).apply { setPadding(0, Ui.dp(this@SettingsActivity, 20f), 0, Ui.dp(this@SettingsActivity, 6f)) })
    }

    private fun note(text: String) = box.addView(Ui.text(this, text, 13f, R.color.text_secondary))

    fun build() {
        l = prefs.l10n()
        box.removeAllViews()
        box.addView(Ui.text(this, l.settings, 22f, bold = true))

        // Language
        section(if (l.nepali) "भाषा / Language" else "Language / भाषा")
        val lang = RadioGroup(this)
        val ne = RadioButton(this).apply { id = 1; text = "नेपाली" }
        val en = RadioButton(this).apply { id = 2; text = "English" }
        lang.addView(ne); lang.addView(en)
        lang.check(if (prefs.nepali) 1 else 2)
        lang.setOnCheckedChangeListener { _, id ->
            prefs.nepali = id == 1
            App.onSettingsChanged(this)
            build()
        }
        box.addView(lang)

        // Weekend
        section(if (l.nepali) "सप्ताहान्त (बिदाका दिन)" else "Weekend days")
        for (w in 0..6) {
            val cb = CheckBox(this).apply { text = l.weekday(w); isChecked = prefs.isWeekend(w) }
            cb.setOnCheckedChangeListener { _, on ->
                prefs.weekendMask = if (on) prefs.weekendMask or (1 shl w) else prefs.weekendMask and (1 shl w).inv()
            }
            box.addView(cb)
        }

        buildMore()
    }

    /** Further sections are added by later stages. */
    private fun buildMore() {}
}
