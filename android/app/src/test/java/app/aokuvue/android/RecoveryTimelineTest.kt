package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class RecoveryTimelineTest {
    @Test fun matchingDurationPreservesPosition() {
        assertEquals(30000L, RecoveryTimeline.resume(30000L, 120000L, 121000L))
    }
    @Test fun incompatibleOrUnknownDurationRestarts() {
        assertEquals(0L, RecoveryTimeline.resume(30000L, 120000L, 130000L))
        assertEquals(0L, RecoveryTimeline.resume(30000L, -1L, 120000L))
        assertEquals(0L, RecoveryTimeline.resume(30000L, 120000L, -1L))
    }
    @Test fun neverSeeksBeyondReplacementEnd() {
        assertEquals(118000L, RecoveryTimeline.resume(120000L, 120000L, 119000L))
    }
}
