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

    @Test fun nativeContractsExposeOnlyImplementedOperations() {
        val registry = ProviderExecution().registry
        assertEquals(setOf(ProviderOperation.SEARCH, ProviderOperation.EPISODES,
            ProviderOperation.SERVERS, ProviderOperation.RESOLVE), registry.get("anikoto")!!.operations)
        assertEquals(setOf(ProviderOperation.SEARCH, ProviderOperation.CHAPTERS,
            ProviderOperation.PAGES), registry.get("mangadex")!!.operations)
        assertEquals(setOf(ProviderOperation.CATALOG), registry.get("episode_catalog")!!.operations)
        assertNull(registry.get("anilist"))
        assertNull(registry.get("manual"))
    }

    @Test fun availabilitySeparatesRegistrationCapabilitiesAndConfiguration() {
        val registry = ProviderExecution().registry
        val directory = SourceDirectory()
        val anime = directory.get("anikoto")!!
        val catalog = directory.get("episode_catalog")!!
        assertEquals(ProviderAvailability.READY, registry.availability(anime, null))
        assertEquals(ProviderAvailability.NOT_NATIVE, registry.availability(directory.get("anilist")!!, null))
        assertEquals(ProviderAvailability.NOT_NATIVE, registry.availability(directory.get("manual")!!, null))
        assertEquals(ProviderAvailability.NOT_REGISTERED, registry.availability(anime.copy(id = "unknown"), null))
        assertEquals(ProviderAvailability.CAPABILITY_MISMATCH,
            registry.availability(anime.copy(capabilities = anime.capabilities.copy(audioTracks = true)), null))
        assertEquals(ProviderAvailability.CAPABILITY_MISMATCH,
            registry.availability(anime.copy(kinds = setOf(SourceKind.MANGA)), null))
        assertEquals(ProviderAvailability.CAPABILITY_MISMATCH,
            registry.availability(catalog.copy(requiresEndpoint = false), null))
        assertEquals(ProviderAvailability.CONFIGURATION_REQUIRED, registry.availability(catalog, null))
        assertEquals(ProviderAvailability.CONFIGURATION_REQUIRED,
            registry.availability(catalog, "https://user:password@example.org/catalog"))
        assertEquals(ProviderAvailability.READY, registry.availability(catalog, "https://example.org/catalog"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateRegistrationCannotReplaceExistingAdapter() {
        val registry = ProviderExecution().registry
        NativeProviderRegistry(registry.all() + registry.get("anikoto")!!)
    }

    @Test(expected = IllegalArgumentException::class)
    fun registrationRequiresAnExecutionContract() {
        ProviderRegistration(object : NativeProvider {
            override val sourceId = "invalid"
        }, SourceKind.ANIME, SourceCapabilities())
    }

    @Test(expected = IllegalArgumentException::class)
    fun registrationRejectsIncompatibleMediaKind() {
        ProviderRegistration(MangaDex(), SourceKind.ANIME, SourceCapabilities(searchable = true))
    }

    @Test(expected = IllegalArgumentException::class)
    fun catalogCannotAdvertiseSearchOperation() {
        ProviderRegistration(EpisodeCatalog(), SourceKind.ANIME,
            SourceCapabilities(searchable = true), requiresEndpoint = true)
    }

    @Test fun additionalAdaptersRegisterWithoutReplacingBuiltIns() {
        val adapter = object : AnimeProvider<String, Int, String, String> {
            override val sourceId = "fixture_anime"
            override fun search(title: String) = listOf(title)
            override fun episodes(series: String) = listOf(1)
            override fun servers(series: String, episode: Int) = listOf("fixture")
            override fun resolve(series: String, server: String) = "https://example.org/video.mp4"
        }
        val registration = ProviderRegistration(adapter, SourceKind.ANIME,
            SourceCapabilities(searchable = true, directPlayback = true))
        val execution = ProviderExecution(additional = listOf(registration))
        assertEquals(4, execution.registry.all().size)
        assertSame(adapter, execution.registry.get("fixture_anime")!!.provider)
        assertNotNull(execution.registry.get("anikoto"))
        assertNotNull(execution.registry.get("mangadex"))
        assertNotNull(execution.registry.get("episode_catalog"))
        assertEquals(listOf("Fixture"), adapter.search("Fixture"))
    }

    @Test fun directoryEntriesWithoutExecutionAdaptersAreNotEligible() {
        val builtIns = SourceDirectory.builtIns()
        val unknown = builtIns.first { it.id == "anikoto" }.copy(id = "unregistered")
        val directory = SourceDirectory(builtIns + unknown)
        assertEquals(listOf("anikoto"), SourcePreferences.eligible(directory, SourceKind.ANIME, null).map { it.id })
    }
}
