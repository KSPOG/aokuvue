package app.aokuvue.android

import org.json.JSONObject
import org.json.JSONArray

/** Optional metadata from an authorized direct-media catalog. Times are milliseconds. */
data class PlaybackMetadata(
    val subtitles: List<Subtitle> = emptyList(),
    val intro: Interval? = null,
    val outro: Interval? = null,
    val mimeType: String? = null
) {
    data class Subtitle(val url: String, val label: String, val language: String?, val defaultTrack: Boolean = false)
    data class Interval(val start: Long, val end: Long) {
        fun target(position: Long, duration: Long): Long? =
            if (duration > 0 && position >= start && position < end && end <= duration) end else null
    }
    fun json(): JSONObject = JSONObject().apply {
        mimeType?.let { put("mimeType", it) }
        put("subtitles", JSONArray().apply {
            subtitles.forEach { track -> put(JSONObject().put("url", track.url).put("label", track.label).put("language", track.language).put("default", track.defaultTrack)) }
        })
        intro?.let { put("intro", JSONObject().put("startMs", it.start).put("endMs", it.end)) }
        outro?.let { put("outro", JSONObject().put("startMs", it.start).put("endMs", it.end)) }
    }
    companion object {
        fun parse(root: JSONObject): PlaybackMetadata {
            val tracks = root.optJSONArray("subtitles")
            val subtitles = (0 until minOf(tracks?.length() ?: 0, 20)).mapNotNull { i ->
                val item = tracks?.optJSONObject(i) ?: return@mapNotNull null
                val url = item.optString("url")
                if (SubtitleSource.mime(url) == null) return@mapNotNull null
                Subtitle(url, item.optString("label", "Subtitle").take(100),
                    item.optString("language", "").take(20).ifBlank { null }, item.optBoolean("default", false))
            }.distinctBy { it.url }
            fun interval(name: String): Interval? {
                val item = root.optJSONObject(name) ?: return null
                val start = item.optLong("startMs", -1)
                val end = item.optLong("endMs", -1)
                return if (start >= 0 && end > start && end <= 86_400_000L) Interval(start, end) else null
            }
            return PlaybackMetadata(subtitles, interval("intro"), interval("outro"), StreamFormat.normalize(root.optString("mimeType")))
        }
    }
}
