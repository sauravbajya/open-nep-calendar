package np.bajra.patro

import android.content.Context

/** App-level hooks. */
object App {
    /** Runs after the first frame of MainActivity. */
    @Suppress("UNUSED_PARAMETER")
    fun onAppOpen(ctx: Context) {}

    /** Language or other display settings changed. */
    @Suppress("UNUSED_PARAMETER")
    fun onSettingsChanged(ctx: Context) {}
}
