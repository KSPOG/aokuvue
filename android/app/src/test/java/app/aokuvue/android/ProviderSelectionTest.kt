package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ProviderSelectionTest {
    @Test fun episodesAreOrderedUniqueAndWithinKnownSeason() {
        val items = listOf(AnikotoSource.Episode(3, "c"), AnikotoSource.Episode(1, "a"),
            AnikotoSource.Episode(1, "duplicate"), AnikotoSource.Episode(0, "invalid"),
            AnikotoSource.Episode(2, "b"))
        assertEquals(listOf(1, 2), ProviderSelection.episodes(items, 2).map { it.number })
        assertEquals(listOf(1, 2, 3), ProviderSelection.episodes(items, 0).map { it.number })
    }

    @Test fun preferredLanguagePrecedesRememberedServer() {
        val items = listOf(AnikotoSource.Server("Z", "dub", "1"),
            AnikotoSource.Server("A", "sub", "2"), AnikotoSource.Server("Z", "sub", "3"),
            AnikotoSource.Server("A", "sub", "2"))
        assertEquals(listOf("3", "2", "1"), ProviderSelection.servers(items, "sub", "Z").map { it.reference })
    }

    @Test fun unknownAudioIsNotMisrepresented() {
        assertEquals("Sub", ProviderSelection.audioLabel("SUB"))
        assertEquals("Dub", ProviderSelection.audioLabel("dub"))
        assertEquals("Unknown audio", ProviderSelection.audioLabel(""))
        assertEquals("raw", ProviderSelection.audioLabel("raw"))
    }
}
