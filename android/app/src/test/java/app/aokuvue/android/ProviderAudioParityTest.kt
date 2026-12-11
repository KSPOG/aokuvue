package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ProviderAudioParityTest {
    @Test fun languageAliasesMatchWithoutMixingAudioGroups() {
        assertTrue(ProviderSelection.matchesAudio("ja-JP", "sub"))
        assertTrue(ProviderSelection.matchesAudio("en-US", "dub"))
        assertFalse(ProviderSelection.matchesAudio("ja", "dub"))
        assertFalse(ProviderSelection.matchesAudio("unknown", "sub"))
        assertEquals("Dub", ProviderSelection.audioLabel("en-GB"))
    }
    @Test fun sharedReferenceDoesNotDiscardDifferentAudioVariants() {
        val sub = AnikotoSource.Server("Example", "sub", "shared")
        val dub = AnikotoSource.Server("Example", "dub", "shared")
        assertEquals(listOf(dub, sub), ProviderSelection.servers(listOf(sub, dub, sub), "en", "Example"))
    }
}
