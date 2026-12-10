package app.aokuvue.android

/** Deterministic ordering for explicitly selected provider series and audio groups. */
object ProviderSelection {
    fun episodes(items: List<AnikotoSource.Episode>, count: Int): List<AnikotoSource.Episode> =
        items.filter { it.number > 0 && (count <= 0 || it.number <= count) }
            .distinctBy { it.number }.sortedBy { it.number }

    fun servers(items: List<AnikotoSource.Server>, language: String, preferredServer: String): List<AnikotoSource.Server> =
        items.distinctBy { it.reference }.sortedWith(
            compareByDescending<AnikotoSource.Server> { it.language.equals(language, true) }
                .thenByDescending { it.name.equals(preferredServer, true) }
                .thenBy { it.name.lowercase(java.util.Locale.ROOT) }
                .thenBy { it.reference }
        )

    fun audioLabel(language: String): String = when (language.lowercase(java.util.Locale.ROOT)) {
        "sub" -> "Sub"
        "dub" -> "Dub"
        else -> language.ifBlank { "Unknown audio" }
    }
}
