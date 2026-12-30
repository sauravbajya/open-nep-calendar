package np.bajra.patro.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.RemoteViews
import np.bajra.patro.MainActivity
import np.bajra.patro.Prefs
import np.bajra.patro.R
import np.bajra.patro.cal.CalendarTable
import np.bajra.patro.cal.TithiCache
import np.bajra.patro.data.Repo
import np.bajra.patro.text.L10n
import np.bajra.patro.ui.CellArt
import np.bajra.patro.ui.Daylight
import np.bajra.patro.ui.Look
import np.bajra.patro.ui.Skin
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The silent, ongoing "today" notification.
 *
 * - Posted once and re-posted only when its content (date, language, data) changes.
 * - Refreshed by one inexact, non-wakeup alarm just after local midnight, plus boot,
 *   app update, time/timezone change, data change and app open. No polling, no wakelocks.
 * - If the user swipes it away (Android 14+ allows that), it stays away until the next
 *   midnight or the next time the app is opened.
 */
object Tray {
    /**
     * DEFAULT importance with sound and vibration disabled: silent, never heads-up, and the
     * status bar icon is shown. (On current Android, IMPORTANCE_LOW notifications are grouped as
     * "silent" and their status bar icons are hidden, which defeats the day-number icon.)
     */
    const val CHANNEL = "today_date"
    private val OLD_CHANNELS = arrayOf("today", "today_exp")
    private const val ID = 1
    const val ACTION_MIDNIGHT = "np.bajra.patro.MIDNIGHT"
    const val ACTION_DISMISSED = "np.bajra.patro.DISMISSED"

    enum class Reason { APP_OPEN, MIDNIGHT, SYSTEM, DATA, SETTINGS }

    /** Its own thread so it can block on data loading (which runs on Repo.io). */
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "patro-tray").apply { isDaemon = true } }

    fun refreshAsync(ctx: Context, reason: Reason, done: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        worker.execute {
            try { refresh(app, reason) } catch (e: Exception) { /* never crash a receiver */ } finally { done?.invoke() }
        }
    }

    fun canPost(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        if (!nm.areNotificationsEnabled()) return false
        val ch = nm.getNotificationChannel(CHANNEL)
        return ch == null || ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun refresh(ctx: Context, reason: Reason) {
        scheduleMidnight(ctx)
        val prefs = Prefs.get(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!prefs.notificationEnabled) {
            nm.cancel(ID); prefs.notifLastContent = null; return
        }
        ensureChannel(ctx, nm)
        if (!canPost(ctx)) return

        val todayEpoch = LocalDate.now().toEpochDay()
        if (reason == Reason.APP_OPEN) {
            prefs.notifDismissedDay = Long.MIN_VALUE
        } else if (prefs.notifDismissedDay == todayEpoch) {
            return // user swiped it away today
        }

        val merged = Repo.loadBlocking(ctx)
        val table = merged.table
        if (!table.isSupported(todayEpoch)) { nm.cancel(ID); prefs.notifLastContent = null; return }

        val d = table.fromEpochDay(todayEpoch)
        val wd = CalendarTable.weekday(todayEpoch)
        val tithi = merged.tithi[d.packed]?.value ?: TithiCache.get(todayEpoch)
        val events = merged.eventsOn(d)

        // BS date only (user's choice), in the script(s) picked in Settings.
        fun date(x: L10n) = "${x.bsDate(d.year, d.month, d.day)} · ${x.weekday(wd)}"
        val title: String
        val text: String
        val l: L10n // for events
        if (prefs.trayLanguage == Prefs.TRAY_BOTH) {
            l = prefs.l10n()
            title = "${date(Prefs.NE)} · ${Prefs.NE.tithi(tithi)}"
            text = "${date(Prefs.EN)} · ${Prefs.EN.tithi(tithi)}"
        } else {
            l = if (prefs.trayLanguage == Prefs.TRAY_NEPALI) Prefs.NE else Prefs.EN
            title = date(l)
            text = "${l.tithi(tithi)}, ${l.paksha(tithi)}"
        }
        val eventText = events.joinToString(" · ") { l.eventName(it.rec.nameNe, it.rec.nameEn) }
        val dayDigits = Prefs.NE.digits(d.day) // always Nepali digits

        val look = Look.of(prefs.theme)
        val light = Skin.preview(ctx, look, prefs.themeMode != Prefs.MODE_SYSTEM && Skin.isDark(ctx), depth = true)
        val night = when (prefs.themeMode) {
            Prefs.MODE_SYSTEM -> Skin.preview(ctx, look, true, depth = true)
            else -> light
        }
        val colors = intArrayOf(panel(light), panel(night), light.color(R.attr.accent), night.color(R.attr.accent)).joinToString(",")
        val sysDark = Build.VERSION.SDK_INT < 31 && isNight(ctx)
        val fingerprint = "$todayEpoch|$dayDigits|$title|$text|$eventText|${look.id}|${prefs.themeMode}|$colors|$sysDark"
        val active = nm.activeNotifications.any { it.id == ID }
        if (active && fingerprint == prefs.notifLastContent) return

        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val dismissed = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, TrayActionReceiver::class.java).setAction(ACTION_DISMISSED),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(Icon.createWithBitmap(dayIcon(ctx, dayDigits)))
            .setContentTitle(title)
            .setContentText(if (eventText.isEmpty()) text else "$text · $eventText")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setLocalOnly(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setDeleteIntent(dismissed)
        val adDay = l.digits(LocalDate.ofEpochDay(todayEpoch).dayOfMonth)
        fun view(layout: Int, body: String) = RemoteViews(ctx.packageName, layout).also { paint(ctx, it, light, night, title, body, dayDigits, adDay, tithi) }
        b.setColor((if (isNight(ctx)) night else light).color(R.attr.accent))
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(view(R.layout.tray_small, if (eventText.isEmpty()) text else "$text · $eventText"))
            .setCustomBigContentView(view(R.layout.tray_big, if (eventText.isEmpty()) text else "$text\n$eventText"))
        if (events.any { it.rec.holiday }) b.setSubText(l.holiday)
        nm.notify(ID, b.build())
        prefs.notifLastContent = fingerprint
    }

    private fun isNight(ctx: Context) =
        ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** The season look has light text on a dark block in both modes; the others use their card colour. */
    private fun panel(s: Skin) = if (s.look == Look.SEASON) (if (s.dark) 0xFF0F3540.toInt() else 0xFF0E4A5A.toInt()) else s.color(R.attr.surface)

    /**
     * Fills a notification layout with the theme. From Android 12 it carries both versions, so it follows the
     * system between light and dark by itself; before that it changes with the next refresh.
     */
    private fun paint(ctx: Context, v: RemoteViews, light: Skin, night: Skin, title: String, text: String, day: String, adDay: String, tithi: Int) {
        v.setTextViewText(R.id.title, title)
        v.setTextViewText(R.id.text, text)
        val m = ctx.resources.displayMetrics
        val la = CellArt(light, m); val na = CellArt(night, m)
        val lb = badge(ctx, la, day, adDay, tithi)
        if (Build.VERSION.SDK_INT >= 31) {
            v.setColorInt(R.id.panel, "setColorFilter", panel(light), panel(night))
            v.setColorInt(R.id.title, "setTextColor", la.ink, na.ink)
            v.setColorInt(R.id.text, "setTextColor", la.ink2, na.ink2)
            v.setIcon(R.id.badge, "setImageIcon", Icon.createWithBitmap(lb), Icon.createWithBitmap(if (night === light) lb else badge(ctx, na, day, adDay, tithi)))
        } else {
            val dark = isNight(ctx)
            val a = if (dark) na else la
            v.setInt(R.id.panel, "setColorFilter", panel(if (dark) night else light))
            v.setTextColor(R.id.title, a.ink)
            v.setTextColor(R.id.text, a.ink2)
            v.setImageViewBitmap(R.id.badge, if (dark) badge(ctx, na, day, adDay, tithi) else lb)
        }
    }

    /** Today's cell from the calendar, as a picture. */
    private fun badge(ctx: Context, art: CellArt, day: String, adDay: String, tithi: Int): Bitmap {
        val dp = ctx.resources.displayMetrics.density
        val w = 54 * dp; val h = 64 * dp
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        art.draw(Canvas(bmp), 0f, 0f, w, h, day, adDay, "", tithi, isToday = true, isSelected = false, isFocused = false, isRed = false, hasEvent = false, eventHoliday = false)
        return bmp
    }

    fun onDismissed(ctx: Context) {
        val prefs = Prefs.get(ctx)
        prefs.notifDismissedDay = LocalDate.now().toEpochDay()
        prefs.notifLastContent = null
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).cancel(ID)
        Prefs.get(ctx).notifLastContent = null
    }

    private fun ensureChannel(ctx: Context, nm: NotificationManager) {
        if (nm.getNotificationChannel(CHANNEL) != null) return
        for (old in OLD_CHANNELS) nm.deleteNotificationChannel(old)
        val l = Prefs.get(ctx).l10n()
        val ch = NotificationChannel(CHANNEL, if (l.nepali) "आजको मिति" else "Today's date", NotificationManager.IMPORTANCE_DEFAULT)
        ch.setShowBadge(false)
        ch.enableVibration(false)
        ch.setSound(null, null)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
    }

    /** One inexact, non-wakeup alarm (RTC, not RTC_WAKEUP); no exact-alarm permission needed. */
    fun scheduleMidnight(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, 2, Intent(ctx, TrayActionReceiver::class.java).setAction(ACTION_MIDNIGHT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        var at = Midnight.next(now)
        // In Auto mode the notification also changes between light and dark.
        if (Prefs.get(ctx).themeMode == Prefs.MODE_AUTO) at = minOf(at, Daylight.next(now))
        am.setWindow(AlarmManager.RTC, at, 15 * 60 * 1000L, pi)
    }

    /** White-on-transparent status bar icon showing the BS day number in Nepali digits. */
    fun dayIcon(ctx: Context, digits: String): Bitmap {
        val px = (24 * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(24)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = px * 0.95f
        }
        val w = p.measureText(digits)
        if (w > px * 0.98f) p.textSize *= px * 0.98f / w
        val y = px / 2f - (p.descent() + p.ascent()) / 2f
        c.drawText(digits, px / 2f, y, p)
        return bmp
    }
}
