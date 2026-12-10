package app.aokuvue.android

import android.content.Context

/** Last actual catalog request outcome, not a synthetic connectivity probe. */
class SourceHealth(context: Context) {
    private val prefs = context.getSharedPreferences("source_health", Context.MODE_PRIVATE)

    enum class Source(val label: String) { ANILIST("AniList"), ANIKOTO("Anikoto"), MANGADEX("MangaDex") }
    data class Reading(val successful: Boolean, val checkedAt: Long)

    fun record(source: Source, successful: Boolean) {
        prefs.edit().putBoolean(source.name + "_ok", successful)
            .putLong(source.name + "_at", System.currentTimeMillis()).apply()
    }

    fun reading(source: Source): Reading? {
        val at = prefs.getLong(source.name + "_at", 0L)
        return if (at > 0) Reading(prefs.getBoolean(source.name + "_ok", false), at) else null
    }

    companion object {
        const val FRESH_MS = 15 * 60 * 1000L
        enum class State(val label: String) {
            UNKNOWN("Not checked"), STALE("Last check expired"), REACHABLE("Last request succeeded"), FAILED("Last request failed")
        }
        fun state(reading: Reading?, now: Long): State = when {
            reading == null -> State.UNKNOWN
            now < reading.checkedAt || now - reading.checkedAt >= FRESH_MS -> State.STALE
            reading.successful -> State.REACHABLE
            else -> State.FAILED
        }
    }
}
