package app.aokuvue.android

import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import java.util.Locale

/** Public MangaDex API adapter. External-only chapters are never treated as image sources. */
class MangaDex : MangaProvider<MangaDex.Series, MangaDex.ChapterPage, MangaDex.Chapter> {
    override val sourceId = "mangadex"
    data class Series(val id: String, val title: String, val year: String)
    data class Chapter(val id: String, val number: String, val title: String, val pages: Int)
    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun uuid(value: String): String {
        require(value.matches(Regex("[0-9a-fA-F-]{36}"))) { "Invalid source ID" }
        return value
    }
    private fun get(path: String): JSONObject {
        val connection = URL("https://api.mangadex.org" + path).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "Aokuvue-Android/0.5.0")
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException(if (status == 429) "MangaDex rate limit reached. Retry later." else "MangaDex HTTP " + status)
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            require(root.optString("result") == "ok") { "MangaDex request failed" }
            return root
        } finally { connection.disconnect() }
    }
    override fun search(title: String): List<Series> {
        val data = get("/manga?limit=20&title=" + encode(title) + "&contentRating%5B%5D=safe&contentRating%5B%5D=suggestive").getJSONArray("data")
        return (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val a = item.optJSONObject("attributes") ?: return@mapNotNull null
            val titles = a.optJSONObject("title") ?: return@mapNotNull null
            val name = titles.optString("en", "").ifBlank { titles.keys().asSequence().map { titles.optString(it) }.firstOrNull { it.isNotBlank() } ?: "Untitled" }
            Series(item.getString("id"), name, a.optString("year", "").let { if (it == "null") "" else it })
        }
    }
    data class ChapterPage(val chapters: List<Chapter>, val nextOffset: Int?)
    override fun chapters(id: String, offset: Int): ChapterPage {
        val result = get("/manga/" + uuid(id) + "/feed?limit=100&offset=" + offset + "&translatedLanguage%5B%5D=en&order%5Bchapter%5D=asc&contentRating%5B%5D=safe&contentRating%5B%5D=suggestive")
        val data = result.getJSONArray("data")
        val chapters = (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val a = item.optJSONObject("attributes") ?: return@mapNotNull null
            if (!a.isNull("externalUrl") || a.optInt("pages") <= 0) return@mapNotNull null
            Chapter(item.getString("id"), a.optString("chapter", "").let { if (it == "null") "" else it },
                a.optString("title", "").let { if (it == "null") "" else it }, a.optInt("pages"))
        }
        val next = offset + data.length()
        return ChapterPage(chapters, if (data.length() > 0 && next < result.optInt("total")) next else null)
    }
    override fun pages(chapter: Chapter): List<String> {
        val result = get("/at-home/server/" + uuid(chapter.id))
        val base = result.getString("baseUrl").trimEnd('/')
        val uri = java.net.URI.create(base)
        require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null) { "Invalid page server" }
        val data = result.getJSONObject("chapter")
        val hash = data.getString("hash")
        require(hash.matches(Regex("[a-fA-F0-9]+"))) { "Invalid chapter hash" }
        val names = data.getJSONArray("data")
        require(names.length() in 1..200) { "Unsupported page count" }
        return (0 until names.length()).map { i ->
            val name = names.getString(i)
            require(name.matches(Regex("[a-zA-Z0-9._-]+")) && name != "." && name != "..") { "Invalid page filename" }
            base + "/data/" + hash + "/" + name
        }
    }
}
