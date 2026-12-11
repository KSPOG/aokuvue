package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class SourceDirectoryTest {
    @Test fun animeAndMangaRoutesAreSeparated() {
        val registry = SourceDirectory()
        assertEquals(listOf("anikoto", "episode_catalog", "anilist", "manual"), registry.forKind(SourceKind.ANIME).map { it.id })
        assertEquals(listOf("mangadex", "anilist", "manual"), registry.forKind(SourceKind.MANGA).map { it.id })
    }

    @Test fun nativeSourcesExcludeUnconfiguredAndCatalogOnlyEntries() {
        val registry = SourceDirectory()
        assertEquals(listOf("anikoto"), registry.native(SourceKind.ANIME).map { it.id })
        assertEquals(listOf("anikoto", "episode_catalog"), registry.native(SourceKind.ANIME, "https://example.org/catalog").map { it.id })
        assertEquals(listOf("anikoto"), registry.native(SourceKind.ANIME, "http://example.org/catalog").map { it.id })
        assertEquals(listOf("mangadex"), registry.native(SourceKind.MANGA).map { it.id })
    }

    @Test fun exactDomainMatchingRejectsLookalikes() {
        val registry = SourceDirectory()
        assertEquals("anikoto", registry.matchDomain("WWW.ANIKOTOTV.TO")?.id)
        assertEquals("mangadex", registry.matchDomain("api.mangadex.org")?.id)
        assertNull(registry.matchDomain("anikototv.to.example.org"))
        assertNull(registry.matchDomain("fakeanikototv.to"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateIdsAreRejected() {
        val source = SourceDirectory.builtIns().first()
        SourceDirectory(listOf(source, source))
    }
}
