package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class TrackPreferencesTest {
    @Test fun resolvesReorderedTrack() {
        assertEquals(1, TrackPreferences.resolve(TrackPreferences.Choice(0, "english"), listOf("japanese", "english")))
    }
    @Test fun rejectsMissingOrAmbiguousTrack() {
        val choice = TrackPreferences.Choice(0, "english")
        assertNull(TrackPreferences.resolve(choice, listOf("japanese")))
        assertNull(TrackPreferences.resolve(choice, listOf("english", "english")))
    }
}
