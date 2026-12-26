package np.bajra.patro

import android.content.Context
import android.content.SharedPreferences
import np.bajra.patro.text.L10n

/** Small settings store. SharedPreferences is a tiny cached read, acceptable for the first frame. */
class Prefs private constructor(private val sp: SharedPreferences) {

    var nepali: Boolean
        get() = sp.getBoolean("nepali", true)
        set(v) = sp.edit().putBoolean("nepali", v).apply()

    /** Bit i set = weekday i (0 = Sunday) is a weekend day. Default: Saturday. */
    var weekendMask: Int
        get() = sp.getInt("weekend", 1 shl 6)
        set(v) = sp.edit().putInt("weekend", v).apply()

    var notificationEnabled: Boolean
        get() = sp.getBoolean("notif", true)
        set(v) = sp.edit().putBoolean("notif", v).apply()

    var askedNotificationPermission: Boolean
        get() = sp.getBoolean("notif_asked", false)
        set(v) = sp.edit().putBoolean("notif_asked", v).apply()

    var autoRefresh: Boolean
        get() = sp.getBoolean("auto_refresh", false)
        set(v) = sp.edit().putBoolean("auto_refresh", v).apply()

    /** Epoch day on which the user swiped the notification away (respected until midnight or app open). */
    var notifDismissedDay: Long
        get() = sp.getLong("notif_dismissed", Long.MIN_VALUE)
        set(v) = sp.edit().putLong("notif_dismissed", v).apply()

    /** Fingerprint of the last posted notification content, to avoid re-posting unchanged content. */
    var notifLastContent: String?
        get() = sp.getString("notif_last", null)
        set(v) = sp.edit().putString("notif_last", v).apply()

    var dataVersion: Int
        get() = sp.getInt("data_version", 0)
        set(v) = sp.edit().putInt("data_version", v).apply()

    fun isWeekend(weekday: Int) = (weekendMask shr weekday) and 1 == 1

    fun l10n() = if (nepali) NE else EN

    companion object {
        private val NE = L10n(true)
        private val EN = L10n(false)
        @Volatile private var instance: Prefs? = null
        fun get(ctx: Context): Prefs = instance ?: synchronized(this) {
            instance ?: Prefs(ctx.applicationContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)).also { instance = it }
        }
    }
}
