package app.aokuvue.android

import java.net.URI
import java.util.Locale

/** Validates explicitly supplied external subtitle URLs without inspecting provider credentials. */
object SubtitleSource {
    fun mime(url: String): String? {
        if (!EpisodeCatalog.validHttps(url)) return null
        return mimeForPath(runCatching { URI(url).path }.getOrNull() ?: return null)
    }
    internal fun mimeForPath(path: String): String? {
        val lower = path.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".vtt") -> "text/vtt"
            lower.endsWith(".srt") -> "application/x-subrip"
            lower.endsWith(".ttml") -> "application/ttml+xml"
            else -> null
        }
    }
}
