package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ProviderPlaybackTest {
    @Test fun directMediaRequiresHttpsAndSupportedExtension() {
        assertTrue(ProviderPlayback.isDirect("https://example.org/video.m3u8?token=fixture"))
        assertTrue(ProviderPlayback.isDirect("https://example.org/video.MP4"))
        assertTrue(ProviderPlayback.isDirect("https://example.org/video.mpd"))
        assertFalse(ProviderPlayback.isDirect("https://example.org/player?id=1"))
        assertFalse(ProviderPlayback.isDirect("http://example.org/video.mp4"))
        assertFalse(ProviderPlayback.isDirect("https://user@example.org/video.mp4"))
    }
    @Test fun seriesMatchesRequireExactProviderAndWatchPath() {
        assertTrue(ProviderPlayback.validSeries("https://anikototv.to/watch/fixture"))
        assertFalse(ProviderPlayback.validSeries("https://anikototv.to.example.org/watch/fixture"))
        assertFalse(ProviderPlayback.validSeries("https://anikototv.to/filter/"))
        assertFalse(ProviderPlayback.validSeries("https://user@anikototv.to/watch/fixture"))
    }
}
