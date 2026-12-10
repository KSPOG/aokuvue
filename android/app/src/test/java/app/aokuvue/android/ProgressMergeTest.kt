package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ProgressMergeTest {
    @Test fun neverReducesProgress() {
        assertEquals(12, ProgressMerge.highest(12, 4))
        assertEquals(12, ProgressMerge.highest(4, 12))
        assertEquals(0, ProgressMerge.highest(-1, -2))
    }
    @Test fun refreshIsThrottledAndHandlesClockChanges() {
        assertTrue(ProgressMerge.due(100, 0))
        assertFalse(ProgressMerge.due(900_999, 1000))
        assertTrue(ProgressMerge.due(901_000, 1000))
        assertTrue(ProgressMerge.due(900, 1000))
    }
}
