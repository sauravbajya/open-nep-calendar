package np.bajra.patro.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Build
import android.util.SparseIntArray
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.View
import java.time.LocalTime
import np.bajra.patro.Prefs
import np.bajra.patro.R

/** The theme types. Each has a light and a dark style in looks.xml. [id] is stored in the settings. */
enum class Look(val id: String, val ne: String, val en: String, val light: Int, val dark: Int, val radius: Float) {
    CLASSIC("classic", "क्लासिक", "Classic", R.style.Look_Light_Classic, R.style.Look_Dark_Classic, 16f),
    BIG_DAY("bigday", "ठूलो गते", "Big day", R.style.Look_Light_BigDay, R.style.Look_Dark_BigDay, 20f),
    MOON("moon", "चन्द्रमा", "Moon", R.style.Look_Light_Moon, R.style.Look_Dark_Moon, 22f),
    SEASON("season", "ऋतु", "Season", R.style.Look_Light_Season, R.style.Look_Dark_Season, 14f),
    GRUVBOX("gruvbox", "Gruvbox", "Gruvbox", R.style.Look_Light_Gruvbox, R.style.Look_Dark_Gruvbox, 4f),
    CATPPUCCIN("catppuccin", "Catppuccin", "Catppuccin", R.style.Look_Light_Catppuccin, R.style.Look_Dark_Catppuccin, 22f),
    MATERIAL("material", "Material You", "Material You", R.style.Look_Light_Material, R.style.Look_Dark_Material, 26f),
    JADE("jade", "Osaka Jade", "Osaka Jade", R.style.Look_Light_Jade, R.style.Look_Dark_Jade, 0f),
    RETRO("retro", "रेट्रो", "Retro", R.style.Look_Light_Retro, R.style.Look_Dark_Retro, 14f),
    EIGHT_BIT("8bit", "८-बिट", "8-bit", R.style.Look_Light_EightBit, R.style.Look_Dark_EightBit, 0f);

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/** The colours and typeface of one look in light or dark, flat or with [depth]. [ctx] must already carry its style. */
class Skin(private val ctx: Context, val look: Look, val dark: Boolean, val depth: Boolean) {
    private val cache = SparseIntArray()

    fun color(attr: Int): Int {
        val i = cache.indexOfKey(attr)
        if (i >= 0) return cache.valueAt(i)
        val tv = TypedValue()
        ctx.theme.resolveAttribute(attr, tv, true)
        return tv.data.also { cache.put(attr, it) }
    }

    /** The look's own typeface, or null for the system one. */
    val face: Typeface? = when (look) {
        Look.BIG_DAY -> ctx.resources.getFont(R.font.anek)
        Look.RETRO -> ctx.resources.getFont(R.font.baloo)
        Look.EIGHT_BIT -> ctx.resources.getFont(if (Prefs.get(ctx).nepali) R.font.pixel else R.font.pixel_latin)
        else -> null
    }
    val bold: Typeface get() = face ?: Typeface.DEFAULT_BOLD

    /** Pixel fonts are only sharp when each font pixel is a whole number of screen pixels. */
    fun size(sp: Float): Float {
        val m = ctx.resources.displayMetrics
        val px = sp * m.scaledDensity
        if (look != Look.EIGHT_BIT) return px
        val grid = 16f * maxOf(1, Math.round(m.density))
        return if (sp >= 19f) grid * 2 else grid
    }

    companion object {
        /** The skin of the activity that was created last; see [apply]. */
        @android.annotation.SuppressLint("StaticFieldLeak") // holds an application context
        lateinit var now: Skin
            private set

        fun isDark(ctx: Context): Boolean = when (Prefs.get(ctx).themeMode) {
            Prefs.MODE_LIGHT -> false
            Prefs.MODE_DARK -> true
            Prefs.MODE_AUTO -> Daylight.isDark(LocalTime.now())
            else -> ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }

        /** Identifies what is on screen, to notice a changed setting. */
        fun key(ctx: Context) = Prefs.get(ctx).theme + isDark(ctx) + Prefs.get(ctx).nepali + Prefs.get(ctx).depth

        /** Call before super.onCreate: sets the style and makes the window draw behind the system bars. */
        fun apply(a: Activity) {
            val look = Look.of(Prefs.get(a).theme)
            val dark = isDark(a)
            val style = if (dark) look.dark else look.light
            a.setTheme(style)
            // Not the activity itself: [now] outlives it.
            val app = a.applicationContext.createConfigurationContext(a.resources.configuration)
            now = Skin(ContextThemeWrapper(app, style), look, dark, Prefs.get(a).depth)
        }

        @Suppress("DEPRECATION")
        fun edgeToEdge(a: Activity) {
            if (Build.VERSION.SDK_INT >= 30) a.window.setDecorFitsSystemWindows(false)
            else a.window.decorView.run {
                systemUiVisibility = systemUiVisibility or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            }
        }

        /** The launch window can only follow the setting on Android 12+. */
        fun rememberForLaunch(a: Activity) {
            if (Build.VERSION.SDK_INT < 31) return
            // A style fixes light or dark, so with "System" and "Auto" the default launch window is the safe choice.
            val mode = Prefs.get(a).themeMode
            val look = Look.of(Prefs.get(a).theme)
            a.splashScreen.setSplashScreenTheme(if (mode == Prefs.MODE_SYSTEM || mode == Prefs.MODE_AUTO) 0 else if (mode == Prefs.MODE_DARK) look.dark else look.light)
        }

        fun preview(ctx: Context, look: Look, dark: Boolean = isDark(ctx), depth: Boolean = Prefs.get(ctx).depth): Skin {
            return Skin(ContextThemeWrapper(ctx, if (dark) look.dark else look.light), look, dark, depth)
        }
    }
}
