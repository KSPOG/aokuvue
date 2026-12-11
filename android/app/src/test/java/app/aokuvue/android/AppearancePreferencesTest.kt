package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class AppearancePreferencesTest {
    @Test fun startupScreenIsValidated() {
        assertEquals("ANIME", AppearancePreferences.validScreen(null))
        assertEquals("ANIME", AppearancePreferences.validScreen("invalid"))
        for (screen in AppearancePreferences.screens) assertEquals(screen, AppearancePreferences.validScreen(screen))
    }
    @Test fun compactLayoutIncreasesDensityWithinBounds() {
        assertEquals(2, AppearancePreferences.columns(360, false))
        assertEquals(3, AppearancePreferences.columns(360, true))
        assertEquals(6, AppearancePreferences.columns(2400, false))
        assertEquals(8, AppearancePreferences.columns(2400, true))
        assertEquals(2, AppearancePreferences.columns(100, true))
        assertTrue(AppearancePreferences.coverHeight(true) < AppearancePreferences.coverHeight(false))
    }
}
