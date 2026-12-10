package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class UpdatePolicyTest {
    @Test fun firstCheckAndClockRegressionAreDue() {
        assertTrue(UpdatePolicy.due(100L, 0L, false))
        assertTrue(UpdatePolicy.due(100L, 200L, true))
    }

    @Test fun successfulChecksHaveDailyCadence() {
        val last = 100L
        assertFalse(UpdatePolicy.due(last + UpdatePolicy.CHECK_INTERVAL - 1, last, true))
        assertTrue(UpdatePolicy.due(last + UpdatePolicy.CHECK_INTERVAL, last, true))
    }

    @Test fun failuresBackOffForAnHour() {
        val last = 100L
        assertFalse(UpdatePolicy.due(last + UpdatePolicy.FAILURE_INTERVAL - 1, last, false))
        assertTrue(UpdatePolicy.due(last + UpdatePolicy.FAILURE_INTERVAL, last, false))
    }

    @Test fun dismissingOneVersionDoesNotSuppressNewVersions() {
        assertFalse(UpdatePolicy.shouldPrompt("0.30.0", "0.30.0"))
        assertTrue(UpdatePolicy.shouldPrompt("0.31.0", "0.30.0"))
        assertTrue(UpdatePolicy.shouldPrompt("0.30.0", ""))
    }
}
