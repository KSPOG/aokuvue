package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ProviderExecutionTest {
    @Test fun executableDescriptorsMatchNativeAdapters() {
        val registry = ProviderExecution()
        val sources = SourceDirectory().all()
        assertEquals(setOf("anikoto", "mangadex", "episode_catalog"),
            sources.filter(registry::supports).map { it.id }.toSet())
    }

    @Test fun configuredCatalogRequiresValidEndpoint() {
        val directory = SourceDirectory()
        assertEquals(listOf("anikoto"), SourcePreferences.eligible(directory, SourceKind.ANIME, null).map { it.id })
        assertEquals(listOf("anikoto"), SourcePreferences.eligible(directory, SourceKind.ANIME, "http://example.org").map { it.id })
        assertEquals(listOf("anikoto", "episode_catalog"), SourcePreferences.eligible(directory, SourceKind.ANIME, "https://example.org/catalog").map { it.id })
        assertEquals(listOf("mangadex"), SourcePreferences.eligible(directory, SourceKind.MANGA, null).map { it.id })
    }
}
