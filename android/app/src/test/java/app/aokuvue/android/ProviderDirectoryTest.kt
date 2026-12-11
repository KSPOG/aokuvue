package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ProviderDirectoryTest {
    @Test fun animeParserRestrictsSectionAndDeduplicates() {
        val html = """<h2>Anime Streaming</h2><a href="/s/anikoto">Anikoto</a><a href="/s/ANIKOTO">Duplicate</a><a href="/s/miruro">Miruro</a><h2>Manga Reading</h2><a href="/s/mangadex">MangaDex</a>"""
        val entries = ProviderDirectory.parseHtml(SourceKind.ANIME, html)
        assertEquals(listOf("anikoto", "miruro"), entries.map { it.id })
        assertTrue(entries.last().multiSource)
    }

    @Test fun mangaParserAndJsonMergePreserveRankOrder() {
        val top = ProviderDirectory.parseHtml(SourceKind.MANGA, """<a href="/s/mangadex">MangaDex</a><a href="/s/example">Example &amp; Books</a>""")
        val low = ProviderDirectory.parseJson("""[{"id":"MangaDex","title":"Duplicate"},{"id":"other","title":"Other","tags":"mult"}]""")
        val merged = ProviderDirectory.merge(top, low)
        assertEquals(listOf("mangadex", "example", "other"), merged.map { it.id })
        assertEquals("Example & Books", merged[1].name)
        assertTrue(merged.last().multiSource)
    }

    @Test fun onlyExactRegisteredNativeIdsAreClassifiedAsNative() {
        val entries = listOf("anikoto", "fakeanikoto", "mangadex").map { ProviderDirectory.Entry(it, it, false) }
        val ranks = ProviderDirectory().rank(SourceKind.ANIME, entries)
        assertEquals(listOf(1, 2, 3), ranks.map { it.rank })
        assertEquals("anikoto", ranks[0].native?.id)
        assertNull(ranks[1].native)
        assertNull(ranks[2].native)
    }

    @Test fun malformedIdsAreRejectedAndAbsentAnimeSectionIsEmpty() {
        assertTrue(ProviderDirectory.parseHtml(SourceKind.ANIME, """<a href="/s/anikoto">Anikoto</a>""").isEmpty())
        assertTrue(ProviderDirectory.parseJson("""[{"id":"../unsafe","title":"Unsafe"},{"id":"valid","title":""}]""").isEmpty())
    }
}
