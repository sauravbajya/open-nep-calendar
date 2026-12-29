package np.bajra.patro.update

import np.bajra.patro.data.DataException
import org.json.JSONException
import org.json.JSONObject

/**
 * A published version, as described by the `update.json` file attached to each GitHub release
 * (written by tools/release.sh). A release file is used rather than the GitHub API because the
 * API's hourly limit is shared by everyone behind the same mobile carrier address.
 */
class Release(val versionCode: Long, val versionName: String, val minSdk: Int, val size: Int, val sha256: String) {

    /** Built here, not read from the file, so a release can only ever point at this repo. */
    val apkUrl get() = "$REPO/releases/download/v$versionName/patro-$versionName.apk"

    companion object {
        const val REPO = "https://github.com/sauravbajya/open-nep-calendar"
        const val LATEST_URL = "$REPO/releases/latest/download/update.json"
        const val MAX_APK_BYTES = 30_000_000
        private val NAME = Regex("[0-9]+(\\.[0-9]+){1,3}")
        private val SHA256 = Regex("[0-9a-f]{64}")

        @Throws(DataException::class)
        fun parse(text: String): Release = try {
            val o = JSONObject(text)
            Release(o.getLong("versionCode"), o.getString("versionName"), o.getInt("minSdk"), o.getInt("size"), o.getString("sha256"))
        } catch (e: JSONException) {
            throw DataException("The update information can't be read")
        }.also {
            if (it.versionCode < 1 || !NAME.matches(it.versionName) || it.size !in 1..MAX_APK_BYTES || !SHA256.matches(it.sha256)) {
                throw DataException("The update information is not valid")
            }
        }
    }
}
