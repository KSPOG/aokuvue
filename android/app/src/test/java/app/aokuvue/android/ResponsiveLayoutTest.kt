package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ResponsiveLayoutTest {
    @Test fun navigationUsesRailOnlyWhenSpaceAndTextPermit() {
        assertFalse(ResponsiveLayout.useRail(719, 1f))
        assertTrue(ResponsiveLayout.useRail(720, 1f))
        assertFalse(ResponsiveLayout.useRail(800, 1.5f))
    }

    @Test fun catalogDensityRespectsAvailableWidthAndFontScale() {
        assertEquals(1, ResponsiveLayout.catalogColumns(320, false, 1f))
        assertEquals(2, ResponsiveLayout.catalogColumns(400, false, 1f))
        assertEquals(3, ResponsiveLayout.catalogColumns(800, false, 1f))
        assertEquals(8, ResponsiveLayout.catalogColumns(2000, true, 1f))
        assertTrue(ResponsiveLayout.catalogColumns(400, true, 2f) < ResponsiveLayout.catalogColumns(400, true, 1f))
    }

    @Test fun controlsStackOnNarrowOrLargeTextScreens() {
        assertTrue(ResponsiveLayout.stackedControls(320, 1f))
        assertTrue(ResponsiveLayout.stackedControls(400, 1.5f))
        assertFalse(ResponsiveLayout.stackedControls(400, 1f))
    }
}
