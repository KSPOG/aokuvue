package app.aokuvue.android

/** Typed execution contracts, independent of provider directory entries. */
interface NativeProvider {
    val sourceId: String
}

interface AnimeProvider<S, E, V, R> : NativeProvider {
    fun search(title: String): List<S>
    fun episodes(series: S): List<E>
    fun servers(series: S, episode: E): List<V>
    fun resolve(series: S, server: V): R
}

interface MangaProvider<S, C, P> : NativeProvider {
    fun search(title: String): List<S>
    fun chapters(id: String, offset: Int): C
    fun pages(chapter: P): List<String>
}

interface ConfiguredAnimeProvider<E> : NativeProvider {
    fun load(endpoint: String, media: MediaTitle): List<E>
}

enum class ProviderOperation {
    SEARCH, EPISODES, SERVERS, RESOLVE, CHAPTERS, PAGES, CATALOG
}

enum class ProviderAvailability {
    NOT_NATIVE, NOT_REGISTERED, CAPABILITY_MISMATCH, CONFIGURATION_REQUIRED, READY
}

/** Registration records describe implemented operations, not live service availability. */
class ProviderRegistration(
    val provider: NativeProvider,
    val kind: SourceKind,
    val capabilities: SourceCapabilities,
    val requiresEndpoint: Boolean = false
) {
    val id: String = provider.sourceId
    val operations: Set<ProviderOperation> = when (provider) {
        is AnimeProvider<*, *, *, *> -> setOf(ProviderOperation.SEARCH, ProviderOperation.EPISODES,
            ProviderOperation.SERVERS, ProviderOperation.RESOLVE)
        is MangaProvider<*, *, *> -> setOf(ProviderOperation.SEARCH, ProviderOperation.CHAPTERS,
            ProviderOperation.PAGES)
        is ConfiguredAnimeProvider<*> -> setOf(ProviderOperation.CATALOG)
        else -> emptySet()
    }

    init {
        require(id.matches(Regex("[a-z][a-z0-9_-]*"))) { "Invalid provider ID" }
        require(operations.isNotEmpty()) { "Provider has no execution contract" }
        require((kind == SourceKind.MANGA) == (provider is MangaProvider<*, *, *>))
        require(requiresEndpoint == (provider is ConfiguredAnimeProvider<*>))
        require(!capabilities.searchable || ProviderOperation.SEARCH in operations)
        require(!capabilities.chapterReading || ProviderOperation.PAGES in operations)
        require(!capabilities.directPlayback || ProviderOperation.RESOLVE in operations || ProviderOperation.CATALOG in operations)
    }

    fun matches(descriptor: SourceDescriptor): Boolean {
        val requested = descriptor.capabilities
        return descriptor.id == id && descriptor.access == SourceAccess.NATIVE &&
            descriptor.kinds == setOf(kind) && descriptor.requiresEndpoint == requiresEndpoint &&
            (!requested.searchable || capabilities.searchable) &&
            (!requested.directPlayback || capabilities.directPlayback) &&
            (!requested.chapterReading || capabilities.chapterReading) &&
            (!requested.subtitles || capabilities.subtitles) &&
            (!requested.audioTracks || capabilities.audioTracks) &&
            (!requested.dubSelection || capabilities.dubSelection)
    }
}

/** Immutable registry; duplicate IDs are rejected instead of silently replacing adapters. */
class NativeProviderRegistry(registrations: Collection<ProviderRegistration>) {
    private val byId = registrations.associateBy { it.id }

    init { require(byId.size == registrations.size) { "Duplicate native provider ID" } }

    fun get(id: String): ProviderRegistration? = byId[id]
    fun all(): List<ProviderRegistration> = byId.values.sortedBy { it.id }
    fun supports(descriptor: SourceDescriptor): Boolean = byId[descriptor.id]?.matches(descriptor) == true

    fun availability(descriptor: SourceDescriptor, endpoint: String?): ProviderAvailability {
        if (descriptor.access != SourceAccess.NATIVE) return ProviderAvailability.NOT_NATIVE
        val registration = get(descriptor.id) ?: return ProviderAvailability.NOT_REGISTERED
        if (!registration.matches(descriptor)) return ProviderAvailability.CAPABILITY_MISMATCH
        if (!descriptor.configured(endpoint)) return ProviderAvailability.CONFIGURATION_REQUIRED
        return ProviderAvailability.READY
    }

    fun eligible(directory: SourceDirectory, kind: SourceKind, endpoint: String?): List<SourceDescriptor> =
        directory.forKind(kind).filter { availability(it, endpoint) == ProviderAvailability.READY }
}

/** Operation-level observation without changing the underlying provider contract. */
private class ObservedAnimeProvider<S, E, V, R>(
    private val delegate: AnimeProvider<S, E, V, R>,
    private val health: SourceHealth
) : AnimeProvider<S, E, V, R> {
    override val sourceId: String get() = delegate.sourceId
    override fun search(title: String): List<S> =
        health.observe(sourceId, ProviderOperation.SEARCH) { delegate.search(title) }
    override fun episodes(series: S): List<E> =
        health.observe(sourceId, ProviderOperation.EPISODES) { delegate.episodes(series) }
    override fun servers(series: S, episode: E): List<V> =
        health.observe(sourceId, ProviderOperation.SERVERS) { delegate.servers(series, episode) }
    override fun resolve(series: S, server: V): R =
        health.observe(sourceId, ProviderOperation.RESOLVE) { delegate.resolve(series, server) }
}

private class ObservedMangaProvider<S, C, P>(
    private val delegate: MangaProvider<S, C, P>,
    private val health: SourceHealth
) : MangaProvider<S, C, P> {
    override val sourceId: String get() = delegate.sourceId
    override fun search(title: String): List<S> =
        health.observe(sourceId, ProviderOperation.SEARCH) { delegate.search(title) }
    override fun chapters(id: String, offset: Int): C =
        health.observe(sourceId, ProviderOperation.CHAPTERS) { delegate.chapters(id, offset) }
    override fun pages(chapter: P): List<String> =
        health.observe(sourceId, ProviderOperation.PAGES) { delegate.pages(chapter) }
}

private class ObservedCatalogProvider<E>(
    private val delegate: ConfiguredAnimeProvider<E>,
    private val health: SourceHealth
) : ConfiguredAnimeProvider<E> {
    override val sourceId: String get() = delegate.sourceId
    override fun load(endpoint: String, media: MediaTitle): List<E> =
        health.observe(sourceId, ProviderOperation.CATALOG) { delegate.load(endpoint, media) }
}

/** Compatibility facade for current activity routes. Additional adapters register independently. */
class ProviderExecution(
    val anime: AnimeProvider<AnikotoSource.Series, AnikotoSource.Episode, AnikotoSource.Server, AnikotoSource.Resolved> = AnikotoSource(),
    val manga: MangaProvider<MangaDex.Series, MangaDex.ChapterPage, MangaDex.Chapter> = MangaDex(),
    val catalog: ConfiguredAnimeProvider<EpisodeCatalog.Episode> = EpisodeCatalog(),
    additional: Collection<ProviderRegistration> = emptyList()
) {
    init {
        require(anime.sourceId == "anikoto" && manga.sourceId == "mangadex" && catalog.sourceId == "episode_catalog")
    }

    val registry = NativeProviderRegistry(listOf(
        ProviderRegistration(anime, SourceKind.ANIME,
            SourceCapabilities(searchable = true, directPlayback = true, dubSelection = true)),
        ProviderRegistration(manga, SourceKind.MANGA,
            SourceCapabilities(searchable = true, chapterReading = true)),
        ProviderRegistration(catalog, SourceKind.ANIME,
            SourceCapabilities(directPlayback = true, subtitles = true, dubSelection = true),
            requiresEndpoint = true)
    ) + additional)

    fun supports(descriptor: SourceDescriptor): Boolean = registry.supports(descriptor)

    companion object {
        /** Runtime execution records operation outcomes using application-scoped storage. */
        fun observed(
            context: android.content.Context,
            anime: AnimeProvider<AnikotoSource.Series, AnikotoSource.Episode, AnikotoSource.Server, AnikotoSource.Resolved> = AnikotoSource(),
            manga: MangaProvider<MangaDex.Series, MangaDex.ChapterPage, MangaDex.Chapter> = MangaDex(),
            catalog: ConfiguredAnimeProvider<EpisodeCatalog.Episode> = EpisodeCatalog()
        ): ProviderExecution {
            val health = SourceHealth(context.applicationContext)
            return ProviderExecution(
                anime = ObservedAnimeProvider(anime, health),
                manga = ObservedMangaProvider(manga, health),
                catalog = ObservedCatalogProvider(catalog, health)
            )
        }
    }
}
