// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    private fun url(version: String) = "$SOURCE/releases/download/v$version/Grand-Skat-$version.apk"

    /** Like GitHub: the checksum beside the APK, fields the app does not know. */
    private fun release(version: String, draft: Boolean = false, apk: String? = url(version)) = """
        {"id":1,"tag_name":"v$version","draft":$draft,"prerelease":true,"body":null,"assets":[
        {"name":"Grand-Skat-$version.apk.sha256","browser_download_url":"${url(version)}.sha256"}
        ${if (apk == null) "" else """,{"name":"Grand-Skat-$version.apk","browser_download_url":"$apk"}"""}]}"""

    private fun pick(vararg releases: String) = Updates.pick(releases.joinToString(",", "[", "]"), "0.2.0")

    @Test
    fun picksTheHighestVersionWhateverTheOrder() {
        val found = pick(release("0.2.1"), release("0.10.0"), release("0.9.3"), release("0.1.0"))
        assertEquals(Update("0.10.0", url("0.10.0")), found)
    }

    @Test
    fun nothingNewerMeansNoUpdate() {
        assertNull(pick())
        assertNull(pick(release("0.2.0"), release("0.1.0")))
    }

    @Test
    fun skipsWhatCannotBeInstalled() {
        assertNull(
            pick(
                release("0.3.0", draft = true),
                release("0.4.0", apk = null),
                release("0.5.0", apk = "https://example.org/Grand-Skat-0.5.0.apk"),
                release("nightly"),
            ),
        )
    }

    @Test
    fun comparesNumbersNotText() {
        assertTrue(Updates.isNewer("0.10.0", "0.9.9"))
        assertTrue(Updates.isNewer("1.0.0", "0.99.99"))
        assertFalse(Updates.isNewer("0.2.0", "0.2.0"))
        assertFalse(Updates.isNewer("0.1.9", "0.2.0"))
        assertFalse(Updates.isNewer("beta", "0.2.0"))
    }
}
