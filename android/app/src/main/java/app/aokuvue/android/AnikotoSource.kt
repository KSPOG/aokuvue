package app.aokuvue.android

import org.json.JSONObject
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/** Android port of the desktop provider's catalog and server discovery boundary. */
class AnikotoSource : AnimeProvider<AnikotoSource.Series, AnikotoSource.Episode, AnikotoSource.Server, AnikotoSource.Resolved> {
    override val sourceId = "anikoto"
    data class Series(val title: String, val url: String)
    data class Episode(val number: Int, val ids: String)
    data class Server(val name: String, val language: String, val reference: String)
    data class Resolved(val url: String, val metadata: PlaybackMetadata)
    private val base = URI("https://anikototv.to/")
    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun request(uri: URI, referer: URI = base, ajax: Boolean = false): String {
        val host = checkNotNull(base.host)
        var current = ProviderRedirect.validate(uri, host)
        val visited = mutableSetOf<URI>()
        while (true) {
            check(visited.add(current)) { "Provider redirect loop" }
            val connection = URL(current.toString()).openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.setRequestProperty("User-Agent", "Aokuvue-Android/0.53.0")
                connection.setRequestProperty("Referer", ProviderRedirect.validate(referer, host).toString())
                if (ajax) connection.setRequestProperty("X-Requested-With", "XMLHttpRequest")
                val code = connection.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    current = ProviderRedirect.next(current, code, connection.getHeaderField("Location"), host, visited)
                    continue
                }
                require(code in 200..299) { "Anikoto HTTP " + code }
                return connection.inputStream.bufferedReader().use { reader ->
                    val out = StringBuilder()
                    val buffer = CharArray(8192)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        require(out.length + count <= 2_000_000) { "Provider response too large" }
                        out.append(buffer, 0, count)
                    }
                    out.toString()
                }
            } finally { connection.disconnect() }
        }
    }
    private fun result(path: String, referer: URI): JSONObject {
        val root = JSONObject(request(base.resolve(path), referer, true))
        require(root.optInt("status") == 200) { "Provider request failed" }
        return root
    }
    override fun search(title: String): List<Series> = parseSearch(request(base.resolve("filter/?keyword=" + encode(title))))
    override fun episodes(series: Series): List<Episode> {
        val watch = URI(series.url)
        val html = request(watch)
        val id = Regex("""id=["']watch-main["'][^>]*data-id=["'](\d+)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1) ?: error("Provider series ID unavailable")
        return parseEpisodes(result("ajax/episode/list/" + id, watch).optString("result"))
    }
    override fun servers(series: Series, episode: Episode): List<Server> =
        parseServers(result("ajax/server/list?servers=" + encode(episode.ids), URI(series.url)).optString("result"))
    override fun resolve(series: Series, server: Server): Resolved {
        val payload = result("ajax/server?get=" + encode(server.reference), URI(series.url)).getJSONObject("result")
        return parseResolved(payload)
    }
    companion object {
        fun parseResolved(payload: JSONObject): Resolved {
            val url = payload.optString("url")
            require(EpisodeCatalog.validHttps(url)) { "Provider returned an invalid URL" }
            // Only consume explicitly supplied, validated millisecond metadata on direct media.
            val metadata = if (ProviderPlayback.isDirect(url, payload.optString("mimeType"))) PlaybackMetadata.parse(payload) else PlaybackMetadata()
            return Resolved(url, metadata)
        }
        private fun clean(value: String) = value.replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").trim()
        private fun attributes(value: String): Map<String, String> =
            Regex("""([\w-]+)=["']([^"']*)["']""").findAll(value)
                .associate { it.groupValues[1].lowercase(java.util.Locale.ROOT) to clean(it.groupValues[2]) }
        fun parseSearch(html: String): List<Series> =
            Regex("""<a\s+class="name d-title"\s+href="([^"]+)"[^>]*>(.*?)</a>""",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(html).mapNotNull {
                val url = runCatching { URI("https://anikototv.to/").resolve(it.groupValues[1]) }.getOrNull()
                val title = clean(it.groupValues[2])
                if (url?.scheme == "https" && url.host == "anikototv.to" && url.userInfo == null && title.isNotBlank())
                    Series(title, url.toString()) else null
            }.distinctBy { it.url }.take(50).toList()
        fun parseEpisodes(html: String): List<Episode> =
            Regex("""<a\s+([^>]*data-id=["'][^"']+["'][^>]*)>""", RegexOption.IGNORE_CASE)
                .findAll(html).mapNotNull {
                    val a = attributes(it.groupValues[1])
                    val number = (a["data-num"] ?: a["data-slug"])?.toIntOrNull()
                    val ids = a["data-ids"].orEmpty()
                    if (number != null && number > 0 && ids.isNotBlank()) Episode(number, ids) else null
                }.distinctBy { it.number }.sortedBy { it.number }.toList()
        fun parseServers(html: String): List<Server> {
            val groups = Regex("""<div class="type" data-type="([^"]*)">(.*?)(?=<div class="type"|$)""",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            return groups.findAll(html).flatMap { group ->
                Regex("""<li\s+([^>]*data-link-id=["'][^"']+["'][^>]*)>(.*?)</li>""",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(group.groupValues[2]).mapNotNull {
                    val reference = attributes(it.groupValues[1])["data-link-id"].orEmpty()
                    if (reference.isBlank()) null else Server(clean(it.groupValues[2]), group.groupValues[1], reference)
                }
            }.distinctBy { it.reference }.toList()
        }
    }
}
