package app.aokuvue.android

import java.util.Locale

/** Diagnostic output deliberately excludes source URLs, request headers and credentials. */
data class PlaybackDiagnostics(
    val state: String,
    val width: Int,
    val height: Int,
    val speed: Float,
    val positionMs: Long,
    val durationMs: Long,
    val recoveryRequests: Int,
    val alternateCount: Int,
    val errorCode: String? = null
) {
    fun summary(): String = buildString {
        appendLine("State: " + state)
        appendLine("Video: " + if (width > 0 && height > 0) "${width} × ${height}" else "Unknown")
        appendLine("Speed: " + String.format(Locale.ROOT, "%.2f×", speed))
        appendLine("Position: " + time(positionMs) + " / " + time(durationMs))
        appendLine("Provider recovery requests: " + recoveryRequests)
        appendLine("Queued alternate streams: " + alternateCount)
        errorCode?.let { appendLine("Playback error: " + it) }
    }.trimEnd()

    companion object {
        fun time(ms: Long): String {
            if (ms < 0) return "Unknown"
            val seconds = ms / 1000
            return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        }
    }
}
