package app.aokuvue.android

/** Shared direct-media resolution policy for initial playback, autoplay and recovery. */
object EpisodeCoordinator {
    data class Selection(val server: AnikotoSource.Server, val resolved: AnikotoSource.Resolved)
    fun resolve(
        servers: List<AnikotoSource.Server>,
        language: String,
        preferredServer: String,
        excluded: Set<String> = emptySet(),
        fetch: (AnikotoSource.Server) -> AnikotoSource.Resolved
    ): Selection {
        val candidates = ProviderSelection.servers(
            servers.filter { language.isBlank() || ProviderSelection.matchesAudio(it.language, language) }, language, preferredServer)
        require(candidates.isNotEmpty()) { "No servers for the selected language" }
        var failed = 0
        var unsupported = 0
        var unchanged = 0
        for (server in candidates.take(5)) {
            val result = runCatching { fetch(server) }.getOrNull()
            if (result == null) { failed++; continue }
            if (!ProviderPlayback.isDirect(result.url, result.metadata.mimeType)) { unsupported++; continue }
            if (result.url in excluded) { unchanged++; continue }
            return Selection(server, result)
        }
        error("No supported direct stream: " + failed + " request failures, " + unsupported + " unsupported responses, " + unchanged + " unchanged URLs")
    }

    fun nextEpisode(items: List<AnikotoSource.Episode>, count: Int, progress: Int): AnikotoSource.Episode? =
        ProviderSelection.episodes(items, count).firstOrNull { it.number > progress }
}
