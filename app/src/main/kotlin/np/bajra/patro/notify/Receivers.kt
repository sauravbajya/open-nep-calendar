package np.bajra.patro.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** System broadcasts that can change "today" or require rescheduling. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            -> {
                val pending = goAsync()
                Tray.refreshAsync(context, Tray.Reason.SYSTEM) { pending.finish() }
                if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    np.bajra.patro.data.RefreshJob.sync(context)
                    np.bajra.patro.update.UpdateJob.sync(context)
                }
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) np.bajra.patro.update.Updater.onAppReplaced(context)
            }
        }
    }
}

/** Our own alarm and notification-dismissal intents (not exported). */
class TrayActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Tray.ACTION_MIDNIGHT -> {
                val pending = goAsync()
                Tray.refreshAsync(context, Tray.Reason.MIDNIGHT) { pending.finish() }
            }
            Tray.ACTION_DISMISSED -> Tray.onDismissed(context)
        }
    }
}
