package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class CompatibleFallbackTest {
    private fun variant(name: String, audio: String, height: Int) =
        EpisodeCatalog.Variant("https://example.org/" + name + ".mp4", "server", audio, height)

    @Test fun exactEpisodeAudioAndQualityAreRequired() {
        val wanted = variant("wanted", "ja", 720)
        val episodes = listOf(
            EpisodeCatalog.Episode(1, listOf(variant("wrong-episode", "sub", 720))),
            EpisodeCatalog.Episode(2, listOf(variant("dub", "en", 720), variant("large", "sub", 1080), wanted))
        )
        assertEquals(wanted, CompatibleFallback.selectCatalog(episodes, 2, "sub", 720, "", emptySet()))
        assertNull(CompatibleFallback.selectCatalog(episodes, 2, "sub", 720, "", setOf(wanted.url)))
        assertNull(CompatibleFallback.selectCatalog(episodes, 3, "sub", 720, "", emptySet()))
        assertNull(CompatibleFallback.selectCatalog(episodes, 2, "unknown", 720, "", emptySet()))
    }

    @Test fun embeddedAndInsecureUrlsAreRejected() {
        val variants = listOf(
            EpisodeCatalog.Variant("https://example.org/player", "a", "sub", 720),
            EpisodeCatalog.Variant("http://example.org/video.mp4", "b", "ja", 720)
        )
        assertNull(CompatibleFallback.selectCatalog(listOf(EpisodeCatalog.Episode(1, variants)), 1, "ja", 0, "", emptySet()))
    }
}
