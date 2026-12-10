package app.aokuvue.android

import java.net.URI
import java.util.Locale

/** Validates explicitly supplied external subtitle URLs without inspecting provider credentials. */
object SubtitleSource {
    fun mime(url: String): String? {
        if (!EpisodeCatalog.validHttps(url)) return null
        val path = runCatching { URI(url).path.lowercase(Locale.ROOT) }.getOrNull() ?: return null
        return when {
            path.endsWith(".vtt") -> "text/vtt"
            path.endsWith(".srt") -> "application/x-subrip"
            path.endsWith(".ttml") -> "application/ttml+xml"
            else -> null
        }
    }
}
