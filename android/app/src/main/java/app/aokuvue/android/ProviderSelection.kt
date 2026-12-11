package app.aokuvue.android

/** Deterministic ordering for explicitly selected provider series and audio groups. */
object ProviderSelection {
    fun episodes(items: List<AnikotoSource.Episode>, count: Int): List<AnikotoSource.Episode> =
        items.filter { it.number > 0 && (count <= 0 || it.number <= count) }
            .distinctBy { it.number }.sortedBy { it.number }

    fun servers(items: List<AnikotoSource.Server>, language: String, preferredServer: String): List<AnikotoSource.Server> =
        items.distinctBy { Triple(it.reference, it.language.lowercase(java.util.Locale.ROOT), it.name) }.sortedWith(
            compareByDescending<AnikotoSource.Server> { matchesAudio(it.language, language) }
                .thenByDescending { it.name.equals(preferredServer, true) }
                .thenBy { it.name.lowercase(java.util.Locale.ROOT) }
                .thenBy { it.reference }
        )

    fun matchesAudio(actual: String, preferred: String): Boolean =
        actual.equals(preferred, true) || CompatibleFallback.sameAudio(actual, preferred)

    fun audioLabel(language: String): String = when (CompatibleFallback.audio(language)) {
        "sub" -> "Sub"
        "dub" -> "Dub"
        else -> language.ifBlank { "Unknown audio" }
    }
}
