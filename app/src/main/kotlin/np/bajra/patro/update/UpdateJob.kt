package np.bajra.patro.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import np.bajra.patro.Prefs
import np.bajra.patro.data.Repo

/** Daily check for a new version, if the user wants it. */
object UpdateJob {
    private const val ID = 2
    private const val PERIOD_MS = 24L * 60 * 60 * 1000

    /** Makes the scheduled job match the settings. [changed] replaces a job that is already there. */
    fun sync(ctx: Context, changed: Boolean = false) {
        val app = ctx.applicationContext
        Repo.io.execute {
            try {
                val js = app.getSystemService(JobScheduler::class.java)
                val prefs = Prefs.get(app)
                val pending = js.getPendingJob(ID) != null
                if (!prefs.autoUpdateCheck) {
                    if (pending) js.cancel(ID)
                } else if (!pending || changed) { // rescheduling restarts the period
                    js.schedule(
                        JobInfo.Builder(ID, ComponentName(app, UpdateJobService::class.java))
                            .setPeriodic(PERIOD_MS)
                            .setRequiredNetworkType(if (prefs.updateWifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
                            .setPersisted(true)
                            .build(),
                    )
                }
            } catch (e: RuntimeException) { /* scheduler unavailable: manual check still works */ }
        }
    }
}

class UpdateJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Updater.checkInBackground(this) { ok -> jobFinished(params, !ok) } // after a failure, retry with back-off
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
