package app.aokuvue.android

import java.net.URI
import java.util.Locale

/** Explicit format hints for authorized media URLs, including extensionless manifests. */
object StreamFormat {
    fun normalize(value: String?): String? = when (value?.trim()?.lowercase(Locale.ROOT)) {
        "hls", "application/vnd.apple.mpegurl", "application/x-mpegurl" -> "application/x-mpegURL"
        "dash", "application/dash+xml" -> "application/dash+xml"
        "mp4", "video/mp4" -> "video/mp4"
        "webm", "video/webm" -> "video/webm"
        else -> null
    }

    fun infer(url: String): String? {
        val path = runCatching { URI(url).path.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
        return when {
            path.endsWith(".m3u8") -> "application/x-mpegURL"
            path.endsWith(".mpd") -> "application/dash+xml"
            path.endsWith(".mp4") -> "video/mp4"
            path.endsWith(".webm") -> "video/webm"
            else -> null
        }
    }

    fun resolve(url: String, hint: String?): String? = normalize(hint) ?: infer(url)
}
