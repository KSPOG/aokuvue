package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class SourceHealthTest {
    @Test fun noReadingIsUnknown() {
        assertEquals(SourceHealth.Companion.State.UNKNOWN, SourceHealth.state(null, 1000))
    }

    @Test fun recentResultsReflectActualOutcome() {
        assertEquals(SourceHealth.Companion.State.REACHABLE, SourceHealth.state(SourceHealth.Reading(true, 1000), 2000))
        assertEquals(SourceHealth.Companion.State.FAILED, SourceHealth.state(SourceHealth.Reading(false, 1000), 2000))
    }

    @Test fun expiredAndFutureReadingsAreStale() {
        assertEquals(SourceHealth.Companion.State.STALE, SourceHealth.state(SourceHealth.Reading(true, 1000), 1000 + SourceHealth.FRESH_MS))
        assertEquals(SourceHealth.Companion.State.STALE, SourceHealth.state(SourceHealth.Reading(false, 2000), 1000))
    }
}
