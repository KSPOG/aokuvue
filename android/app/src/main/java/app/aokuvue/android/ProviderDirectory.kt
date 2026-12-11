package app.aokuvue.android

import org.json.JSONArray
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/** Directory listings are informational. Only registered native integrations are actionable here. */
class ProviderDirectory(private val registry: SourceDirectory = SourceDirectory()) {
    data class Entry(val id: String, val name: String, val multiSource: Boolean, val licensed: Boolean = false)
    data class Ranked(val entry: Entry, val rank: Int, val native: SourceDescriptor?)
    data class Snapshot(val entries: List<Entry>, val live: Boolean)

    fun rank(kind: SourceKind, entries: List<Entry>): List<Ranked> =
        entries.mapIndexed { index, entry ->
            val source = registry.get(entry.id)?.takeIf { kind in it.kinds && it.access == SourceAccess.NATIVE && !it.requiresEndpoint }
            Ranked(entry, index + 1, source)
        }

    fun refresh(kind: SourceKind, fallback: Snapshot): Snapshot {
        val entries = if (kind == SourceKind.ANIME) {
            val top = runCatching { parseHtml(kind, fetch("https://everythingmoe.com/")) }.getOrDefault(emptyList())
            val low = runCatching { parseJson(fetch("https://everythingmoe.com/data/lowsec/anime.json")) }.getOrDefault(emptyList())
            merge(top, low)
        } else runCatching {
            parseHtml(kind, fetch("https://everythingmoe.com/section/manga"))
        }.getOrDefault(emptyList())
        val minimum = if (kind == SourceKind.ANIME) maxOf(20, kotlin.math.ceil(fallback.entries.size * .6).toInt()) else 20
        return if (entries.size >= minimum) Snapshot(entries, true) else fallback
    }

    private fun fetch(address: String): String {
        val connection = URL(address).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 8000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "Aokuvue-Android/0.40")
            connection.setRequestProperty("Accept", "text/html,application/json")
            require(connection.responseCode in 200..299) { "Directory request failed" }
            return connection.inputStream.bufferedReader().use { reader ->
                val out = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(out.length + count <= 2_000_000) { "Directory response too large" }
                    out.append(buffer, 0, count)
                }
                out.toString()
            }
        } finally { connection.disconnect() }
    }

    companion object {
        private val anchor = Regex("""<a\b[^>]*href\s*=\s*["']/s/([a-zA-Z0-9_-]+)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val animeSection = Regex("""Anime(?:\s|<[^>]+>)+Streaming(.*?)(?:Donghua(?:\s|<[^>]+>)+Streaming|Manga(?:\s|<[^>]+>)+Reading)""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val knownLicensed = setOf("crunchyroll", "netflix", "hidive", "hulu", "retrocrush", "oceanveilnet", "mangaplus", "bookwalker", "rakutenkobo")
        private val knownMulti = setOf("miruro", "anisnatch", "otakuu")
        private fun id(value: String) = value.trim().lowercase(Locale.ROOT).takeIf { it.matches(Regex("[a-z0-9_-]{1,100}")) }
        private fun name(value: String) = value.replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")
            .replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim().take(200)

        fun parseJson(raw: String): List<Entry> {
            val array = JSONArray(raw)
            return (0 until minOf(array.length(), 1000)).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val key = id(item.optString("id")) ?: return@mapNotNull null
                val label = name(item.optString("title"))
                if (label.isBlank()) return@mapNotNull null
                val tags = item.optString("tags").lowercase(Locale.ROOT).split(Regex("[,;\\s]+"))
                Entry(key, label, "mult" in tags, key in knownLicensed || "licensed" in tags)
            }.distinctBy { it.id }
        }

        fun parseHtml(kind: SourceKind, raw: String): List<Entry> {
            val section = if (kind == SourceKind.ANIME) animeSection.find(raw)?.groupValues?.get(1) ?: return emptyList() else raw
            return anchor.findAll(section).take(1000).mapNotNull {
                val key = id(it.groupValues[1]) ?: return@mapNotNull null
                if (kind == SourceKind.ANIME && key == "animekai") return@mapNotNull null
                val body = it.groupValues[2]
                val label = name(body)
                if (label.isBlank()) return@mapNotNull null
                Entry(key, label, key in knownMulti || body.contains("MULT", true), key in knownLicensed)
            }.distinctBy { it.id }.toList()
        }

        fun merge(top: List<Entry>, low: List<Entry>): List<Entry> =
            (top + low).groupBy { it.id }.values.map { group ->
                group.first().copy(multiSource = group.any { it.multiSource }, licensed = group.any { it.licensed })
            }

        fun filter(rows: List<Ranked>, query: String, nativeOnly: Boolean, licensedOnly: Boolean): List<Ranked> {
            val term = query.trim()
            return rows.filter {
                (!nativeOnly || it.native != null) && (!licensedOnly || it.entry.licensed) &&
                    (term.isEmpty() || it.entry.name.contains(term, true) || it.entry.id.contains(term, true))
            }
        }
    }
}
