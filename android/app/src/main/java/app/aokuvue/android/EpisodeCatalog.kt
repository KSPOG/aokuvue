package app.aokuvue.android

import android.net.Uri
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Adapter for an authorized HTTPS episode catalog. The catalog is keyed by AniList ID,
 * never by an approximate title match. No authentication or DRM bypass is performed.
 */
class EpisodeCatalog : ConfiguredAnimeProvider<EpisodeCatalog.Episode> {
    override val sourceId = "episode_catalog"
    data class Variant(val url: String, val server: String, val language: String, val height: Int, val metadata: PlaybackMetadata = PlaybackMetadata())
    data class Episode(val number: Int, val variants: List<Variant>)

    override fun load(endpoint: String, media: MediaTitle): List<Episode> {
        require(media.type == "ANIME")
        require(validHttps(endpoint)) { "Enter an HTTPS catalog endpoint" }
        val uri = Uri.parse(endpoint).buildUpon()
            .appendQueryParameter("anilistId", media.id.toString()).build()
        val connection = URL(uri.toString()).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("Episode catalog HTTP " + status)
            val body = connection.inputStream.bufferedReader().use { reader ->
                val out = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(out.length + count <= 2_000_000) { "Catalog response too large" }
                    out.append(buffer, 0, count)
                }
                out.toString()
            }
            return parse(body, media)
        } finally { connection.disconnect() }
    }

    companion object {
        fun validHttps(value: String): Boolean {
            return runCatching {
                val uri = java.net.URI(value)
                uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null
            }.getOrDefault(false)
        }
        fun parse(body: String, media: MediaTitle): List<Episode> {
            val root = JSONObject(body)
            require(root.getInt("anilistId") == media.id) { "Provider returned a different anime or season" }
            val episodes = root.getJSONArray("episodes")
            require(episodes.length() <= 2000) { "Too many episodes" }
            val result = mutableMapOf<Int, MutableList<Variant>>()
            for (i in 0 until episodes.length()) {
                val entry = episodes.optJSONObject(i) ?: continue
                val number = entry.opt("number")?.toString()?.toIntOrNull() ?: continue
                if (number < 1 || (media.count > 0 && number > media.count)) continue
                val variants = entry.optJSONArray("variants") ?: continue
                for (j in 0 until minOf(variants.length(), 50)) {
                    val item = variants.optJSONObject(j) ?: continue
                    val url = item.optString("url")
                    if (!validHttps(url)) continue
                    val language = item.optString("language", "unknown").lowercase(java.util.Locale.ROOT)
                    result.getOrPut(number) { mutableListOf() }.add(Variant(url,
                        item.optString("server", "Default"), language, item.optInt("height").coerceAtLeast(0), PlaybackMetadata.parse(item)))
                }
            }
            return result.entries.sortedBy { it.key }.map { Episode(it.key, it.value.distinctBy { v -> Triple(v.url, v.language, v.server) }) }
        }
        fun ordered(variants: List<Variant>, language: String, height: Int, server: String): List<Variant> =
            variants.sortedWith(compareBy<Variant> { if (it.language.equals(language, true) || (CompatibleFallback.audio(language) != null && CompatibleFallback.audio(it.language) == CompatibleFallback.audio(language))) 0 else 1 }
                .thenBy { if (height == 0 || it.height == 0 || it.height <= height) 0 else 1 }
                .thenBy { if (server.isBlank() || it.server == server) 0 else 1 }
                .thenByDescending { it.height })
    }
}
