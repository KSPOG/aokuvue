package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class WatchPolicyTest {
    @Test fun exactThresholdIsInclusive() {
        assertFalse(WatchPolicy.reached(849, 1000, 85))
        assertTrue(WatchPolicy.reached(850, 1000, 85))
        assertFalse(WatchPolicy.reached(999, 1000, 100))
        assertTrue(WatchPolicy.reached(1000, 1000, 100))
    }
    @Test fun invalidDurationAndPositionNeverMarkWatched() {
        assertFalse(WatchPolicy.reached(1000, 0, 85))
        assertFalse(WatchPolicy.reached(1000, Long.MIN_VALUE, 85))
        assertFalse(WatchPolicy.reached(-1, 1000, 85))
    }
    @Test fun policyBoundsAreEnforced() {
        assertFalse(WatchPolicy.reached(499, 1000, 0))
        assertTrue(WatchPolicy.reached(500, 1000, 0))
        assertFalse(WatchPolicy.reached(999, 1000, 200))
        assertEquals(5000L, WatchPolicy.seekInterval(0))
        assertEquals(10000L, WatchPolicy.seekInterval(10))
        assertEquals(60000L, WatchPolicy.seekInterval(100))
    }
}
