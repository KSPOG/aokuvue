package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class EpisodeCatalogTest {
    private val media = MediaTitle(123, "Fixture", "ANIME", "", "", "TV", "", 12, 0)
    @Test fun rejectsWrongSeason() {
        assertThrows(IllegalArgumentException::class.java) {
            EpisodeCatalog.parse("""{"anilistId":124,"episodes":[]}""", media)
        }
    }
    @Test fun rejectsInvalidHttps() {
        assertFalse(EpisodeCatalog.validHttps("http://example.org/video"))
        assertFalse(EpisodeCatalog.validHttps("https://user@example.org/video"))
        assertFalse(EpisodeCatalog.validHttps("https://"))
        assertTrue(EpisodeCatalog.validHttps("https://example.org/video.m3u8"))
    }
    @Test fun validatesAndDeduplicatesEpisodes() {
        val result = EpisodeCatalog.parse("""
            {"anilistId":123,"episodes":[
                {"number":2,"variants":[{"url":"https://example.org/2.mp4"},{"url":"https://example.org/2.mp4"}]},
                {"number":1,"variants":[{"url":"http://example.org/1.mp4"},{"url":"https://example.org/1.mp4"}]},
                {"number":13,"variants":[{"url":"https://example.org/13.mp4"}]}
            ]}
        """.trimIndent(), media)
        assertEquals(listOf(1,2), result.map { it.number })
        assertEquals(listOf(1,1), result.map { it.variants.size })
    }
    @Test fun prefersLanguageAndResolutionLimitBeforeServer() {
        val variants = listOf(
            EpisodeCatalog.Variant("https://example.org/a", "preferred", "ja", 1080),
            EpisodeCatalog.Variant("https://example.org/b", "alternate", "ja", 720),
            EpisodeCatalog.Variant("https://example.org/c", "preferred", "en", 720)
        )
        assertEquals(variants[1], EpisodeCatalog.ordered(variants, "ja", 720, "preferred").first())
    }
}
