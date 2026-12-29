package np.bajra.patro

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import np.bajra.patro.data.RefreshJob
import np.bajra.patro.notify.Tray
import np.bajra.patro.update.UpdateJob

/** App-level hooks. */
object App {
    const val REQ_NOTIF = 7

    /** Runs after the first frame of MainActivity. */
    fun onAppOpen(a: Activity) {
        val prefs = Prefs.get(a)
        if (Build.VERSION.SDK_INT >= 33 && prefs.notificationEnabled && !prefs.askedNotificationPermission &&
            a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.askedNotificationPermission = true
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
        Tray.refreshAsync(a, Tray.Reason.APP_OPEN)
        RefreshJob.sync(a)
        UpdateJob.sync(a)
    }

    /** Language or other display settings changed. */
    fun onSettingsChanged(ctx: Context) {
        Tray.refreshAsync(ctx, Tray.Reason.SETTINGS)
    }
}
