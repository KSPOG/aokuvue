package app.aokuvue.android

/** Stable source IDs and capability metadata, independent of Android activity classes. */
enum class SourceKind { ANIME, MANGA }
enum class SourceAccess { NATIVE, CATALOG_ONLY, MANUAL }
enum class SourceRoute { ANIKOTO, MANGADEX, EPISODE_CATALOG, LINKS, MANUAL }

data class SourceCapabilities(
    val searchable: Boolean = false,
    val directPlayback: Boolean = false,
    val chapterReading: Boolean = false,
    val subtitles: Boolean = false,
    val audioTracks: Boolean = false,
    val dubSelection: Boolean = false
)

data class SourceDescriptor(
    val id: String,
    val name: String,
    val kinds: Set<SourceKind>,
    val access: SourceAccess,
    val capabilities: SourceCapabilities,
    val priority: Int,
    val route: SourceRoute,
    val requiresEndpoint: Boolean = false,
    val domains: Set<String> = emptySet()
) {
    init {
        require(id.matches(Regex("[a-z][a-z0-9_-]*")))
        require(name.isNotBlank() && kinds.isNotEmpty())
    }

    fun configured(endpoint: String?): Boolean =
        !requiresEndpoint || EpisodeCatalog.validHttps(endpoint.orEmpty())
}

/** A registry of implemented integrations, not a list of arbitrary provider websites. */
class SourceDirectory(descriptors: List<SourceDescriptor> = builtIns()) {
    private val byId = descriptors.associateBy { it.id }

    init { require(byId.size == descriptors.size) { "Duplicate source ID" } }

    fun get(id: String): SourceDescriptor? = byId[id]
    fun all(): List<SourceDescriptor> = byId.values.sortedWith(compareBy<SourceDescriptor> { it.priority }.thenBy { it.id })
    fun forKind(kind: SourceKind): List<SourceDescriptor> = all().filter { kind in it.kinds }
    fun native(kind: SourceKind, endpoint: String? = null): List<SourceDescriptor> =
        forKind(kind).filter { it.access == SourceAccess.NATIVE && it.configured(endpoint) }

    fun matchDomain(host: String): SourceDescriptor? {
        val normalized = host.trim().lowercase(java.util.Locale.ROOT).removePrefix("www.")
        return all().firstOrNull { source -> source.domains.any { it == normalized } }
    }

    companion object {
        fun builtIns(): List<SourceDescriptor> = listOf(
            SourceDescriptor("anikoto", "Anikoto", setOf(SourceKind.ANIME), SourceAccess.NATIVE,
                SourceCapabilities(searchable = true, directPlayback = true, subtitles = true, audioTracks = true, dubSelection = true),
                10, SourceRoute.ANIKOTO, domains = setOf("anikototv.to")),
            SourceDescriptor("mangadex", "MangaDex", setOf(SourceKind.MANGA), SourceAccess.NATIVE,
                SourceCapabilities(searchable = true, chapterReading = true), 10, SourceRoute.MANGADEX,
                domains = setOf("mangadex.org", "api.mangadex.org")),
            SourceDescriptor("episode_catalog", "Configured episode catalog", setOf(SourceKind.ANIME), SourceAccess.NATIVE,
                SourceCapabilities(directPlayback = true, subtitles = true, audioTracks = true, dubSelection = true),
                20, SourceRoute.EPISODE_CATALOG, requiresEndpoint = true),
            SourceDescriptor("anilist", "AniList provider links", setOf(SourceKind.ANIME, SourceKind.MANGA), SourceAccess.CATALOG_ONLY,
                SourceCapabilities(), 30, SourceRoute.LINKS, domains = setOf("anilist.co", "graphql.anilist.co")),
            SourceDescriptor("manual", "Direct HTTPS media", setOf(SourceKind.ANIME, SourceKind.MANGA), SourceAccess.MANUAL,
                SourceCapabilities(directPlayback = true, chapterReading = true, subtitles = true, audioTracks = true),
                40, SourceRoute.MANUAL)
        )
    }
}
