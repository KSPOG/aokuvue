package app.aokuvue.android

/** Strict, opt-in recovery across already configured and confirmed sources. */
object CompatibleFallback {
    fun audio(language: String): String? = when (language.trim().lowercase(java.util.Locale.ROOT)) {
        "sub", "ja", "jpn", "ja-jp" -> "sub"
        "dub", "en", "eng", "en-us", "en-gb" -> "dub"
        else -> null
    }

    fun sameAudio(left: String, right: String): Boolean =
        audio(left)?.let { it == audio(right) } ?: false

    fun selectCatalog(
        episodes: List<EpisodeCatalog.Episode>, number: Int, language: String,
        height: Int, preferredServer: String, excluded: Set<String>
    ): EpisodeCatalog.Variant? {
        val audio = audio(language) ?: return null
        val candidates = episodes.filter { it.number == number }.flatMap { it.variants }
            .filter { audio(it.language) == audio && it.url !in excluded &&
                ProviderPlayback.isDirect(it.url, it.metadata.mimeType) &&
                (height <= 0 || it.height == 0 || it.height <= height) }
        return EpisodeCatalog.ordered(candidates, language, height, preferredServer).firstOrNull()
    }

    data class Stream(val url: String, val metadata: PlaybackMetadata, val source: String)
}
