package np.bajra.patro.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import np.bajra.patro.Prefs

/** Optional monthly refresh of URL sources, on unmetered networks only. Off by default. */
object RefreshJob {
    private const val ID = 1
    private const val PERIOD_MS = 30L * 24 * 60 * 60 * 1000

    /** Makes the scheduled job match the setting. Cheap; runs off the main thread. */
    fun sync(ctx: Context) {
        val app = ctx.applicationContext
        Repo.io.execute {
            try {
                val js = app.getSystemService(JobScheduler::class.java)
                val pending = js.getPendingJob(ID) != null
                if (!Prefs.get(app).autoRefresh) {
                    if (pending) js.cancel(ID)
                } else if (!pending) { // rescheduling an existing job would restart its period
                    js.schedule(
                        JobInfo.Builder(ID, ComponentName(app, RefreshJobService::class.java))
                            .setPeriodic(PERIOD_MS)
                            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                            .setPersisted(true)
                            .build(),
                    )
                }
            } catch (e: RuntimeException) { /* scheduler unavailable: manual refresh still works */ }
        }
    }
}

class RefreshJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        SourceOps.refreshInBackground(this) { jobFinished(params, false) }
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
