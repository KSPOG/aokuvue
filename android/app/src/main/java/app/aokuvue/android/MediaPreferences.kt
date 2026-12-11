package app.aokuvue.android

import android.content.Context

class MediaPreferences(private val context: Context) {
    private val prefs = context.getSharedPreferences("media_settings", Context.MODE_PRIVATE)
    fun autoplay(id: Int) = prefs.getBoolean("autoplay_$id", prefs.getBoolean("default_autoplay", true))
    fun language(id: Int) = prefs.getString("language_$id", prefs.getString("default_language", "ja")) ?: "ja"
    fun height(id: Int) = prefs.getInt("height_$id", prefs.getInt("default_height", 0))
    fun set(id: Int, autoplay: Boolean, language: String, height: Int) {
        prefs.edit().putBoolean("autoplay_$id", autoplay).putString("language_$id", language)
            .putInt("height_$id", height).apply()
    }
    fun setDefaults(autoplay: Boolean, language: String, height: Int) {
        prefs.edit().putBoolean("default_autoplay", autoplay).putString("default_language", language)
            .putInt("default_height", height).apply()
    }
    fun resetSeries(id: Int) {
        TrackPreferences(context).clearAll(id)
        prefs.edit().remove("autoplay_" + id).remove("language_" + id).remove("height_" + id)
            .remove("skip_intro_" + id).remove("skip_outro_" + id).remove("speed_" + id)
            .remove("subtitles_" + id).remove("subtitle_language_" + id).apply()
    }
    fun hasOverrides(id: Int): Boolean = listOf("autoplay_", "language_", "height_", "skip_intro_", "skip_outro_", "speed_", "subtitles_", "subtitle_language_").any { prefs.contains(it + id) }
    fun setAdvancedDefaults(intro: Boolean, outro: Boolean, speed: Float, subtitles: Boolean, language: String?) {
        prefs.edit().putBoolean("default_skip_intro", intro).putBoolean("default_skip_outro", outro)
            .putFloat("default_speed", speed.coerceIn(0.5f, 2f)).putBoolean("default_subtitles", subtitles)
            .putString("default_subtitle_language", language.orEmpty()).apply()
    }
    fun position(id: Int, episode: Int, uri: String): Long =
        if (prefs.getString("uri_${id}_$episode", "") == uri) prefs.getLong("position_${id}_$episode", 0L) else 0L
    fun remember(id: Int, episode: Int, uri: String, position: Long, metadata: PlaybackMetadata = PlaybackMetadata()) {
        prefs.edit().putString("uri_${id}_$episode", uri).putLong("position_${id}_$episode", position.coerceAtLeast(0))
            .putString("metadata_${id}_$episode", metadata.json().toString())
            .putInt("last_episode_$id", episode).apply()
    }
    fun metadata(id: Int, episode: Int, uri: String): PlaybackMetadata {
        if (lastUri(id, episode) != uri) return PlaybackMetadata()
        return runCatching { PlaybackMetadata.parse(org.json.JSONObject(prefs.getString("metadata_" + id + "_" + episode, "{}").orEmpty())) }.getOrDefault(PlaybackMetadata())
    }
    fun autoSkipIntro(id: Int) = prefs.getBoolean("skip_intro_" + id, prefs.getBoolean("default_skip_intro", false))
    fun autoSkipOutro(id: Int) = prefs.getBoolean("skip_outro_" + id, prefs.getBoolean("default_skip_outro", false))
    fun setAutoSkip(id: Int, intro: Boolean, outro: Boolean) {
        prefs.edit().putBoolean("skip_intro_" + id, intro).putBoolean("skip_outro_" + id, outro).apply()
    }
    fun speed(id: Int): Float = prefs.getFloat("speed_" + id, prefs.getFloat("default_speed", 1f)).coerceIn(0.5f, 2f)
    fun setSpeed(id: Int, speed: Float) { prefs.edit().putFloat("speed_" + id, speed.coerceIn(0.5f, 2f)).apply() }
    fun subtitles(id: Int): Boolean = prefs.getBoolean("subtitles_" + id, prefs.getBoolean("default_subtitles", true))
    fun subtitleLanguage(id: Int): String? = prefs.getString("subtitle_language_" + id, prefs.getString("default_subtitle_language", "")).orEmpty().ifBlank { null }
    fun setSubtitles(id: Int, enabled: Boolean, language: String?) {
        prefs.edit().putBoolean("subtitles_" + id, enabled).putString("subtitle_language_" + id, language.orEmpty()).apply()
    }
    fun subtitleSize(): Int = prefs.getInt("subtitle_size", 20).coerceIn(12, 40)
    fun setSubtitleSize(size: Int) { prefs.edit().putInt("subtitle_size", size.coerceIn(12, 40)).apply() }
    fun autoMarkWatched(): Boolean = prefs.getBoolean("auto_mark_watched", true)
    fun watchPercentage(): Int = prefs.getInt("watch_percentage", 100).coerceIn(50, 100)
    fun autoNext(id: Int): Boolean = prefs.getBoolean("auto_next_episode", autoplay(id))
    fun seekSeconds(): Int = prefs.getInt("seek_seconds", 10).coerceIn(5, 60)
    fun setWatchPolicy(mark: Boolean, percentage: Int, autoNext: Boolean, seek: Int) {
        prefs.edit().putBoolean("auto_mark_watched", mark).putInt("watch_percentage", percentage.coerceIn(50, 100))
            .putBoolean("auto_next_episode", autoNext).putInt("seek_seconds", seek.coerceIn(5, 60)).apply()
    }
    fun lastEpisode(id: Int) = prefs.getInt("last_episode_$id", 1)
    fun lastUri(id: Int, episode: Int) = prefs.getString("uri_${id}_$episode", "") ?: ""
    fun readerPage(id: Int, chapter: Int, source: String): Int =
        if (prefs.getString("reader_source_${id}_$chapter", "") == source) prefs.getInt("reader_page_${id}_$chapter", 0) else 0
    fun rememberPage(id: Int, chapter: Int, source: String, page: Int) {
        prefs.edit().putString("reader_source_${id}_$chapter", source).putInt("reader_page_${id}_$chapter", page).apply()
    }
    fun providerPage(id: Int, source: String): Int = prefs.getInt("provider_page_" + id + "_" + source, 0)
    fun rememberProviderPage(id: Int, source: String, page: Int) {
        prefs.edit().putInt("provider_page_" + id + "_" + source, page).apply()
    }
}
