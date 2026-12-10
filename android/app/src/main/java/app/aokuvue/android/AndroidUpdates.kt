package app.aokuvue.android

import org.json.JSONArray
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** GitHub Android prereleases are intentionally included; desktop releases are ignored. */
object AndroidUpdates {
    data class Release(val version: String, val page: String, val apk: String)
    private fun parts(value: String): List<Int>? {
        if (!Regex("[0-9]+\\.[0-9]+\\.[0-9]+").matches(value)) return null
        return value.split('.').map { it.toIntOrNull() ?: return null }
    }
    fun newer(candidate: String, installed: String): Boolean {
        val a = parts(candidate) ?: return false
        val b = parts(installed) ?: return false
        for (i in 0..2) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }
    fun select(releases: JSONArray, installed: String): Release? {
        var best: Release? = null
        for (i in 0 until releases.length()) {
            val item = releases.optJSONObject(i) ?: continue
            if (item.optBoolean("draft", true)) continue
            val tag = item.optString("tag_name")
            if (!tag.startsWith("android-v")) continue
            val version = tag.removePrefix("android-v")
            if (!newer(version, installed)) continue
            val name = "Aokuvue-Android-v" + version + ".apk"
            val page = "https://github.com/KSPOG/aokuvue/releases/tag/" + tag
            val apk = "https://github.com/KSPOG/aokuvue/releases/download/" + tag + "/" + name
            val assets = item.optJSONArray("assets") ?: continue
            val found = (0 until assets.length()).any { index ->
                val asset = assets.optJSONObject(index)
                asset != null && asset.optString("name") == name && asset.optString("state") == "uploaded" &&
                    asset.optString("browser_download_url") == apk && asset.optLong("size") > 0L
            }
            if (found && (best == null || newer(version, best.version))) best = Release(version, page, apk)
        }
        return best
    }
    fun check(installed: String): Release? {
        val connection = URL("https://api.github.com/repos/KSPOG/aokuvue/releases?per_page=100").openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "Aokuvue-Android")
            val code = connection.responseCode
            if (code != 200) error("GitHub update check failed (HTTP " + code + ")")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(8192)
                val result = StringBuilder()
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    check(result.length + count <= 4_000_000) { "Release response too large" }
                    result.append(buffer, 0, count)
                }
                result.toString()
            }
            return select(JSONArray(body), installed)
        } finally { connection.disconnect() }
    }
}
