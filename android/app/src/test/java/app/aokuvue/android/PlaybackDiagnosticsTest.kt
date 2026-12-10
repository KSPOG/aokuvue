package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class PlaybackDiagnosticsTest {
    @Test fun formatsElapsedTimeAndUnknownDuration() {
        assertEquals("1:01:01", PlaybackDiagnostics.time(3661999))
        assertEquals("0:00:00", PlaybackDiagnostics.time(0))
        assertEquals("Unknown", PlaybackDiagnostics.time(Long.MIN_VALUE))
    }

    @Test fun reportContainsUsefulPlaybackFacts() {
        val report = PlaybackDiagnostics("Playing", 1920, 1080, 1.25f, 60000, 120000, 2, 1).summary()
        assertTrue(report.contains("1920 × 1080"))
        assertTrue(report.contains("1.25×"))
        assertTrue(report.contains("0:01:00 / 0:02:00"))
        assertTrue(report.contains("Provider recovery requests: 2"))
        assertFalse(report.contains("Playback error:"))
    }

    @Test fun reportHandlesUnavailableVideoAndErrorCode() {
        val report = PlaybackDiagnostics("Failed", 0, 0, 1f, 0, -1, 0, 0, "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED").summary()
        assertTrue(report.contains("Video: Unknown"))
        assertTrue(report.contains("Playback error: ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"))
        assertFalse(report.contains("https://"))
    }
}
