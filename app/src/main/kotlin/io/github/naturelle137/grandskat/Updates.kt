// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat

import io.github.naturelle137.grandskat.engine.EngineJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

const val SOURCE = "https://github.com/naturelle137/Grand-Skat"

/** A released version and its APK. */
@Serializable
data class Update(val version: String, val url: String)

/** Asks GitHub for releases; the only use of the network. */
object Updates {
    // Not `releases/latest`: it leaves out pre-releases.
    private const val RELEASES = "https://api.github.com/repos/naturelle137/Grand-Skat/releases?per_page=20"
    private const val TIMEOUT = 15_000
    private val VERSION = Regex("""(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

    /** The newest version above the installed one, `null` if there is none. */
    suspend fun newest(): Result<Update?> = withContext(Dispatchers.IO) {
        runCatching { pick(fetch(), BuildConfig.VERSION_NAME) }
    }

    fun isNewer(version: String, than: String = BuildConfig.VERSION_NAME): Boolean {
        val a = parse(version) ?: return false
        val b = parse(than) ?: return false
        return ORDER.compare(a, b) > 0
    }

    private fun fetch(): String {
        val connection = URL(RELEASES).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT
            connection.readTimeout = TIMEOUT
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub refuses requests without a name.
            connection.setRequestProperty("User-Agent", "Grand-Skat")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    internal fun pick(releases: String, installed: String): Update? =
        EngineJson.decodeFromString<List<Release>>(releases)
            .filterNot { it.draft }
            .mapNotNull { release ->
                // A release without its APK is still being uploaded.
                val apk = release.assets.find { it.name.endsWith(".apk") && it.url.startsWith("$SOURCE/releases/download/") }
                apk?.let { Update(release.tag.removePrefix("v"), it.url) }
            }
            .filter { isNewer(it.version, installed) }
            .maxWithOrNull(compareBy(ORDER) { checkNotNull(parse(it.version)) })

    private val ORDER = compareBy<List<Int>>({ it[0] }, { it[1] }, { it[2] })

    private fun parse(version: String) = VERSION.matchEntire(version)?.groupValues?.drop(1)?.map(String::toInt)

    @Serializable
    private class Release(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean = false,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private class Asset(val name: String, @SerialName("browser_download_url") val url: String)
}
