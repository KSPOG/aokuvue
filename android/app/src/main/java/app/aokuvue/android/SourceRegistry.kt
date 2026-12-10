package app.aokuvue.android

import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import android.net.Uri

data class ProviderLink(val name: String, val url: String, val label: String)
data class SourceResult(val links: List<ProviderLink>, val episodes: List<ProviderLink>)

interface SourceAdapter {
    val name: String
    fun discover(media: MediaTitle): SourceResult
}

class AniListSourceAdapter : SourceAdapter {
    override val name = "AniList"
    override fun discover(media: MediaTitle): SourceResult {
        val query = """
            query Sources(@id: Int!) {
                Media(id: @id) {
                    id
                    externalLinks { site url type language }
                    streamingEpisodes { title url site }
                }
            }
        """.trimIndent().replace('@', 36.toChar())
        val payload = JSONObject().put("query", query).put("variables", JSONObject().put("id", media.id))
        val connection = URL("https://graphql.anilist.co").openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("AniList HTTP " + status)
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (root.has("errors")) throw IllegalStateException("Source discovery failed.")
            val result = root.getJSONObject("data").getJSONObject("Media")
            require(result.getInt("id") == media.id) { "Title identity mismatch" }
            val links = result.optJSONArray("externalLinks") ?: JSONArray()
            val episodes = result.optJSONArray("streamingEpisodes") ?: JSONArray()
            val desiredType = if (media.type == "ANIME") "STREAMING" else "OTHER"
            val providers = (0 until links.length()).mapNotNull { i ->
                val item = links.optJSONObject(i) ?: return@mapNotNull null
                val url = item.optString("url")
                val type = item.optString("type")
                if (!validHttps(url) || (type != desiredType && !(media.type == "MANGA" && type == "INFO"))) return@mapNotNull null
                ProviderLink(item.optString("site", "Provider"), url, item.optString("language", "").takeUnless { it == "null" } ?: "")
            }
            val ep = (0 until episodes.length()).mapNotNull { i ->
                val item = episodes.optJSONObject(i) ?: return@mapNotNull null
                val url = item.optString("url")
                if (!validHttps(url)) return@mapNotNull null
                ProviderLink(item.optString("site", "Provider"), url, item.optString("title", "Episode"))
            }
            return SourceResult(providers.distinctBy { it.url }, ep.distinctBy { it.url })
        } finally { connection.disconnect() }
    }

    private fun validHttps(value: String): Boolean {
        val uri = Uri.parse(value)
        return uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null
    }
}

class SourceRegistry(private val adapters: List<SourceAdapter> = listOf(AniListSourceAdapter())) {
    data class Discovery(val source: String, val result: SourceResult?, val error: String?)
    fun discover(media: MediaTitle): List<Discovery> = adapters.map { adapter ->
        runCatching { adapter.discover(media) }.fold(
            onSuccess = { Discovery(adapter.name, it, null) },
            onFailure = { Discovery(adapter.name, null, it.message ?: "Source unavailable") }
        )
    }
}
