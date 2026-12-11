package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class EpisodeCoordinatorTest {
    private fun server(name: String, language: String = "sub") = AnikotoSource.Server(name, language, name)
    private fun stream(url: String) = AnikotoSource.Resolved(url, PlaybackMetadata())

    @Test fun skipsFailedUnsupportedAndPreviouslyAttemptedStreams() {
        val calls = mutableListOf<String>()
        val selected = EpisodeCoordinator.resolve(
            listOf(server("D"), server("C"), server("B"), server("A"), server("Dub", "dub")),
            "sub", "A", setOf("https://example.org/old.mp4")
        ) {
            calls.add(it.name)
            when (it.name) {
                "A" -> error("Unavailable")
                "B" -> stream("https://example.org/embed")
                "C" -> stream("https://example.org/old.mp4")
                else -> stream("https://example.org/new.mp4")
            }
        }
        assertEquals(listOf("A", "B", "C", "D"), calls)
        assertEquals("D", selected.server.name)
    }

    @Test fun resolutionBudgetAndLanguageAreEnforced() {
        var calls = 0
        val result = runCatching {
            EpisodeCoordinator.resolve((1..8).map { server("S" + it) } + server("Dub", "dub"), "sub", "") {
                assertEquals("sub", it.language)
                calls++
                stream("https://example.org/embed")
            }
        }
        assertTrue(result.isFailure)
        assertEquals(5, calls)
    }

    @Test fun nextEpisodeRespectsKnownEpisodeCount() {
        val episodes = listOf(AnikotoSource.Episode(4, "4"), AnikotoSource.Episode(2, "2"), AnikotoSource.Episode(1, "1"))
        assertEquals(2, EpisodeCoordinator.nextEpisode(episodes, 3, 1)?.number)
        assertNull(EpisodeCoordinator.nextEpisode(episodes, 3, 2))
    }

    @Test fun explicitSeasonAndPartMatchesRankHigher() {
        val expected = "Example Season 3 Part 2"
        val exact = AnikotoSource.Series(expected, "https://example.org/exact")
        val otherSeason = AnikotoSource.Series("Example Season 2 Part 2", "https://example.org/season")
        val otherPart = AnikotoSource.Series("Example Season 3 Part 1", "https://example.org/part")
        assertEquals(exact, ProviderTitleMatcher.rank(listOf(expected), listOf(otherSeason, otherPart, exact)).first())
        assertTrue(ProviderTitleMatcher.score(expected, otherSeason.title) < ProviderTitleMatcher.score(expected, otherPart.title))
    }

    @Test fun aliasesAndUnicodeTitlesAreSupported() {
        val candidate = AnikotoSource.Series("進撃の巨人", "https://example.org/title")
        assertEquals(1.0, ProviderTitleMatcher.score("進撃の巨人", candidate.title), 0.0)
        val media = MediaTitle(1, "Example", "ANIME", "", "", "", "", 12, 0, listOf(candidate.title))
        assertEquals(media, MediaTitle.fromSaved(media.json()))
        assertEquals(candidate, ProviderTitleMatcher.rank(listOf(media.title) + media.aliases,
            listOf(AnikotoSource.Series("Unrelated", "https://example.org/other"), candidate)).first())
    }
}
