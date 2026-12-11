package app.aokuvue.android

/** Typed provider operations, with stable IDs shared by the routing registry.
 * Catalog-only and manual sources deliberately have no native execution adapter.
 */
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

class ProviderExecution(
    val anime: AnimeProvider<AnikotoSource.Series, AnikotoSource.Episode, AnikotoSource.Server, AnikotoSource.Resolved> = AnikotoSource(),
    val manga: MangaProvider<MangaDex.Series, MangaDex.ChapterPage, MangaDex.Chapter> = MangaDex(),
    val catalog: ConfiguredAnimeProvider<EpisodeCatalog.Episode> = EpisodeCatalog()
) {
    private val providers = listOf(anime, manga, catalog).associateBy { it.sourceId }

    init {
        require(providers.size == 3)
        require(anime.sourceId == "anikoto" && manga.sourceId == "mangadex" && catalog.sourceId == "episode_catalog")
    }

    fun supports(descriptor: SourceDescriptor): Boolean =
        descriptor.access == SourceAccess.NATIVE && providers.containsKey(descriptor.id)
}
