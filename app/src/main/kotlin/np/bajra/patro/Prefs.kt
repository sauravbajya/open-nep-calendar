package np.bajra.patro

import android.content.Context
import android.content.SharedPreferences
import np.bajra.patro.text.L10n

/** Small settings store. SharedPreferences is a tiny cached read, acceptable for the first frame. */
class Prefs private constructor(private val sp: SharedPreferences) {

    var nepali: Boolean
        get() = sp.getBoolean("nepali", true)
        set(v) = sp.edit().putBoolean("nepali", v).apply()

    /** Light, dark, the phone's own setting or by the time of day: one of the MODE_ constants. */
    var themeMode: Int
        get() = sp.getInt("theme_mode", MODE_SYSTEM)
        set(v) = sp.edit().putInt("theme_mode", v).apply()

    /** Id of the chosen np.bajra.patro.ui.Look. */
    var theme: String
        get() = sp.getString("theme", null) ?: "classic"
        set(v) = sp.edit().putString("theme", v).apply()

    /** Shadows and shading in the calendar; off = flat. */
    var depth: Boolean
        get() = sp.getBoolean("depth", false)
        set(v) = sp.edit().putBoolean("depth", v).apply()

    /** Bit i set = weekday i (0 = Sunday) is a weekend day. Default: Saturday. */
    var weekendMask: Int
        get() = sp.getInt("weekend", 1 shl 6)
        set(v) = sp.edit().putInt("weekend", v).apply()

    var notificationEnabled: Boolean
        get() = sp.getBoolean("notif", true)
        set(v) = sp.edit().putBoolean("notif", v).apply()

    /** Notification text language: one of the TRAY_ constants. Independent of the app language. */
    var trayLanguage: Int
        get() = sp.getInt("tray_lang", TRAY_BOTH)
        set(v) = sp.edit().putInt("tray_lang", v).apply()

    var askedNotificationPermission: Boolean
        get() = sp.getBoolean("notif_asked", false)
        set(v) = sp.edit().putBoolean("notif_asked", v).apply()

    var autoRefresh: Boolean
        get() = sp.getBoolean("auto_refresh", false)
        set(v) = sp.edit().putBoolean("auto_refresh", v).apply()

    var autoUpdateCheck: Boolean
        get() = sp.getBoolean("update_auto", true)
        set(v) = sp.edit().putBoolean("update_auto", v).apply()

    var updateWifiOnly: Boolean
        get() = sp.getBoolean("update_wifi", true)
        set(v) = sp.edit().putBoolean("update_wifi", v).apply()

    /** The update.json of a newer version found by the last check. */
    var foundUpdate: String?
        get() = sp.getString("update_found", null)
        set(v) = sp.edit().putString("update_found", v).apply()

    /** Version code the user was last notified about. */
    var notifiedUpdate: Long
        get() = sp.getLong("update_notified", 0)
        set(v) = sp.edit().putLong("update_notified", v).apply()

    /** Epoch day on which the user swiped the notification away (respected until midnight or app open). */
    var notifDismissedDay: Long
        get() = sp.getLong("notif_dismissed", Long.MIN_VALUE)
        set(v) = sp.edit().putLong("notif_dismissed", v).apply()

    /** Fingerprint of the last posted notification content, to avoid re-posting unchanged content. */
    var notifLastContent: String?
        get() = sp.getString("notif_last", null)
        set(v) = sp.edit().putString("notif_last", v).apply()

    fun isWeekend(weekday: Int) = (weekendMask shr weekday) and 1 == 1

    fun l10n() = if (nepali) NE else EN

    companion object {
        const val MODE_SYSTEM = 0
        const val MODE_LIGHT = 1
        const val MODE_DARK = 2
        const val MODE_AUTO = 3
        const val TRAY_BOTH = 0
        const val TRAY_NEPALI = 1
        const val TRAY_ENGLISH = 2
        val NE = L10n(true)
        val EN = L10n(false)
        @Volatile private var instance: Prefs? = null
        fun get(ctx: Context): Prefs = instance ?: synchronized(this) {
            instance ?: Prefs(ctx.applicationContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)).also { instance = it }
        }
    }
}
