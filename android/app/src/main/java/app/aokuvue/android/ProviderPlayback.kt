package app.aokuvue.android

import android.content.Context
import java.net.URI

/** Only direct HTTPS media responses are eligible for native playback. */
class ProviderPlayback(context: Context) {
    private val prefs = context.getSharedPreferences("anikoto_matches", Context.MODE_PRIVATE)
    data class Match(val series: AnikotoSource.Series, val server: String, val language: String)
    fun match(id: Int): Match? {
        val url = prefs.getString("url_" + id, "").orEmpty()
        if (!validSeries(url)) return null
        return Match(AnikotoSource.Series(prefs.getString("title_" + id, "").orEmpty(), url),
            prefs.getString("server_" + id, "").orEmpty(), prefs.getString("language_" + id, "").orEmpty())
    }
    fun remember(id: Int, series: AnikotoSource.Series, server: String = "", language: String = "") {
        require(validSeries(series.url))
        prefs.edit().putString("url_" + id, series.url).putString("title_" + id, series.title)
            .putString("server_" + id, server).putString("language_" + id, language).apply()
    }
    fun rememberStream(id: Int, number: Int, url: String, metadata: PlaybackMetadata = PlaybackMetadata()) {
        val series = match(id)?.series?.url ?: return
        prefs.edit().putString("stream_" + id + "_" + number, url)
            .putString("stream_series_" + id + "_" + number, series)
            .putString("stream_metadata_" + id + "_" + number, metadata.json().toString()).apply()
    }
    fun ownsStream(id: Int, number: Int, url: String): Boolean {
        val series = match(id)?.series?.url ?: return false
        return prefs.getString("stream_" + id + "_" + number, null) == url &&
            prefs.getString("stream_series_" + id + "_" + number, null) == series
    }
    fun streamMetadata(id: Int, number: Int, url: String): PlaybackMetadata {
        if (!ownsStream(id, number, url)) return PlaybackMetadata()
        return runCatching { PlaybackMetadata.parse(org.json.JSONObject(prefs.getString("stream_metadata_" + id + "_" + number, "{}").orEmpty())) }.getOrDefault(PlaybackMetadata())
    }
    fun clear(id: Int) {
        prefs.edit().remove("url_" + id).remove("title_" + id).remove("server_" + id).remove("language_" + id).apply()
    }
    fun resolve(match: Match, number: Int, excluded: Set<String> = emptySet()): AnikotoSource.Resolved {
        val source = AnikotoSource()
        val episode = source.episodes(match.series).firstOrNull { it.number == number }
            ?: error("Episode not available")
        val servers = source.servers(match.series, episode)
        val candidates = servers.filter { match.language.isBlank() || it.language.equals(match.language, true) }
            .let { ProviderSelection.servers(it, match.language, match.server) }
        var failed = 0
        var unsupported = 0
        var unchanged = 0
        if (candidates.isEmpty()) error("No servers for the selected language")
        for (server in candidates.take(5)) {
            val resolved = runCatching { source.resolve(match.series, server) }.getOrNull()
            if (resolved == null) { failed++; continue }
            if (!isDirect(resolved.url)) { unsupported++; continue }
            if (resolved.url in excluded) { unchanged++; continue }
            return resolved
        }
        error("No supported direct stream: " + failed + " request failures, " + unsupported + " unsupported responses, " + unchanged + " unchanged URLs")
    }
    companion object {
        fun validSeries(value: String): Boolean = runCatching {
            val uri = URI(value)
            uri.scheme == "https" && uri.host == "anikototv.to" && uri.userInfo == null &&
                uri.path.startsWith("/watch/")
        }.getOrDefault(false)
        fun isDirect(value: String): Boolean = runCatching {
            val uri = URI(value)
            EpisodeCatalog.validHttps(value) && listOf(".m3u8", ".mp4", ".mpd").any { uri.path.endsWith(it, true) }
        }.getOrDefault(false)
    }
}
