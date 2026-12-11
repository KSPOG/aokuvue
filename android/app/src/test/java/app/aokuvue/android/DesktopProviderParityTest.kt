package app.aokuvue.android

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DesktopProviderParityTest {
    @Test fun installmentMismatchIsPenalized() {
        assertTrue(ProviderTitleMatcher.score("Example III", "Example Season 3") >
            ProviderTitleMatcher.score("Example III", "Example Season 2"))
        assertTrue(ProviderTitleMatcher.score("Example III", "Example III") >
            ProviderTitleMatcher.score("Example III", "Example II"))
    }

    @Test fun fractionalEpisodesAreNotRenumberedAndSharedUrlsKeepAudioVariants() {
        val media = MediaTitle(123, "Fixture", "ANIME", "", "", "", "", 12, 0)
        val episodes = EpisodeCatalog.parse("""{
          "anilistId":123,"episodes":[
            {"number":1.5,"variants":[{"url":"https://example.org/special.mp4","language":"ja"}]},
            {"number":2,"variants":[
              {"url":"https://example.org/video.mp4","language":"ja"},
              {"url":"https://example.org/video.mp4","language":"en"}
            ]}
          ]
        }""", media)
        assertEquals(listOf(2), episodes.map { it.number })
        assertEquals(setOf("ja","en"), episodes.single().variants.map { it.language }.toSet())
    }

    @Test fun defaultSubtitleFlagSurvivesPersistence() {
        val metadata = PlaybackMetadata.parse(JSONObject("""{
          "subtitles":[{"url":"https://example.org/english.vtt","language":"en","default":true}]
        }"""))
        assertTrue(metadata.subtitles.single().defaultTrack)
        assertEquals(metadata, PlaybackMetadata.parse(metadata.json()))
    }

    @Test fun unknownAudioIsNotAutomaticallyMatched() {
        assertTrue(CompatibleFallback.sameAudio("sub", "ja-JP"))
        assertTrue(CompatibleFallback.sameAudio("dub", "en"))
        assertFalse(CompatibleFallback.sameAudio("sub", "dub"))
        assertFalse(CompatibleFallback.sameAudio("unknown", "unknown"))
    }
}
