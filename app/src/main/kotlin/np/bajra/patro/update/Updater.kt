package np.bajra.patro.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import np.bajra.patro.Prefs
import np.bajra.patro.SettingsActivity
import np.bajra.patro.data.DataException
import np.bajra.patro.data.Fetcher
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Checks GitHub for a newer release, downloads it and hands it to Android's installer.
 * Android asks the user to confirm, and refuses an APK signed with a different key.
 */
object Updater {
    enum class State { IDLE, CHECKING, DOWNLOADING, INSTALLING }

    private const val CHANNEL = "updates"
    private const val NOTIFICATION_ID = 2

    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "patro-update").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    // Main-thread state, shown in Settings.
    var state = State.IDLE; private set
    var percent = 0; private set
    var error: String? = null; private set
    /** True after a check in this process found nothing newer. */
    var upToDate = false; private set
    var listener: (() -> Unit)? = null

    private fun set(s: State, err: String? = null) {
        state = s; error = err
        listener?.invoke()
    }

    /** The newer release found by the last check, if it is still newer than this app. */
    fun available(ctx: Context): Release? {
        val r = Prefs.get(ctx).foundUpdate?.let { try { Release.parse(it) } catch (e: DataException) { null } }
        return r?.takeIf { isNewer(ctx, it) }
    }

    private fun isNewer(ctx: Context, r: Release) = r.versionCode > installedCode(ctx) && r.minSdk <= Build.VERSION.SDK_INT

    @Suppress("DEPRECATION")
    private fun installedCode(ctx: Context): Long =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }

    fun installedName(ctx: Context): String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"

    fun onMeteredNetwork(ctx: Context) = ctx.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    private fun checkBlocking(ctx: Context): Release? {
        val text = Fetcher.get(Release.LATEST_URL, null, null, maxBytes = 10_000).text!!
        val r = Release.parse(text).takeIf { isNewer(ctx, it) }
        Prefs.get(ctx).foundUpdate = if (r != null) text else null
        return r
    }

    /** "Check for updates" in Settings. */
    fun check(ctx: Context) {
        if (state != State.IDLE) return
        val app = ctx.applicationContext
        upToDate = false
        set(State.CHECKING)
        run {
            val found = checkBlocking(app)
            main.post { upToDate = found == null; set(State.IDLE) }
        }
    }

    /** The scheduled check: only ever shows a notification, once per version. [done] gets whether it worked. */
    fun checkInBackground(ctx: Context, done: (Boolean) -> Unit) {
        val app = ctx.applicationContext
        worker.execute {
            val ok = try {
                val r = checkBlocking(app)
                val prefs = Prefs.get(app)
                if (r != null && prefs.notifiedUpdate != r.versionCode) {
                    notifyAvailable(app, r)
                    prefs.notifiedUpdate = r.versionCode
                }
                main.post { listener?.invoke() }
                true
            } catch (e: Exception) { false }
            done(ok)
        }
    }

    /** Downloads [r] (unless an intact copy is already here) and opens the installer. */
    fun downloadAndInstall(ctx: Context, r: Release) {
        if (state != State.IDLE) return
        val app = ctx.applicationContext
        percent = 0
        set(State.DOWNLOADING)
        run {
            val apk = apkFile(app)
            if (!Fetcher.matches(apk, r.size, r.sha256)) {
                apk.parentFile!!.mkdirs()
                Fetcher.download(r.apkUrl, apk, r.size, r.sha256) { p ->
                    main.post { if (state == State.DOWNLOADING) { percent = p; listener?.invoke() } }
                }
            }
            main.post { set(State.INSTALLING) }
            install(app, apk)
        }
    }

    private fun run(work: () -> Unit) = worker.execute {
        try { work() } catch (e: Exception) {
            main.post { set(State.IDLE, e.message ?: e.javaClass.simpleName) }
        }
    }

    private fun apkFile(ctx: Context) = File(File(ctx.cacheDir, "update"), "patro.apk")

    private fun install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        for (s in installer.mySessions) try { installer.abandonSession(s.sessionId) } catch (e: RuntimeException) { /* already finished */ }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        params.setSize(apk.length())
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("patro.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // The installer adds the result to this intent, so it has to be mutable. It is explicit.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(ctx, 3, Intent(ctx, InstallReceiver::class.java), flags).intentSender)
        }
    }

    internal fun onInstallStatus(ctx: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                // Back to IDLE at once: if the prompt is closed or lost, the button can be used again.
                set(State.IDLE)
                if (confirm != null) ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> set(State.IDLE)
            else -> set(State.IDLE, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Android could not install the update ($status)")
        }
    }

    /** After this app was replaced: the download and the notification are no longer needed. */
    fun onAppReplaced(ctx: Context) {
        val app = ctx.applicationContext
        worker.execute {
            if (available(app) != null) return@execute
            Prefs.get(app).foundUpdate = null
            apkFile(app).delete()
            app.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        }
    }

    private fun notifyAvailable(ctx: Context, r: Release) {
        val l = Prefs.get(ctx).l10n()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, l.s("एप अद्यावधिक", "App updates"), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            ctx, 4, SettingsActivity.updatesIntent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            NOTIFICATION_ID,
            Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(l.s("Patro ${l.digits(r.versionName)} उपलब्ध छ", "Patro ${r.versionName} is available"))
                .setContentText(l.s("अद्यावधिक गर्न थिच्नुहोस्", "Tap to update"))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}

/** Gets install results from Android (not exported). */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.onInstallStatus(context, intent)
}
