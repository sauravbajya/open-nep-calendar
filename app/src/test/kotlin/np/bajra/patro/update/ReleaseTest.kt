package np.bajra.patro.update

import np.bajra.patro.data.DataException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReleaseTest {
    private fun json(name: String = "1.2", code: Int = 3, size: Int = 1000, sha: String = "ab".repeat(32)) =
        """{"versionCode":$code,"versionName":"$name","minSdk":26,"size":$size,"sha256":"$sha"}"""

    @Test fun parses() {
        val r = Release.parse(json())
        assertEquals(3, r.versionCode)
        assertEquals("https://github.com/sauravbajya/open-nep-calendar/releases/download/v1.2/patro-1.2.apk", r.apkUrl)
    }

    @Test fun rejectsBadFiles() {
        for (bad in listOf("", "<html>", "{}", json(name = "../../x"), json(name = "1"), json(code = 0), json(size = 0), json(size = 99_000_000), json(sha = "zz"))) {
            assertThrows(bad, DataException::class.java) { Release.parse(bad) }
        }
    }
}
