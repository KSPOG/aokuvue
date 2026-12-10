package app.aokuvue.android

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PlaybackMetadataTest {
    @Test fun validatesSubtitleTracksAndRoundTripsMetadata() {
        val value = PlaybackMetadata.parse(JSONObject("""
            {"subtitles":[{"url":"https://example.org/en.vtt","label":"English","language":"en"},
            {"url":"http://example.org/bad.srt"},{"url":"https://example.org/en.vtt"}],
            "intro":{"startMs":1000,"endMs":90000}}
        """))
        assertEquals(1, value.subtitles.size)
        assertEquals("en", value.subtitles.single().language)
        assertEquals(value, PlaybackMetadata.parse(value.json()))
    }
    @Test fun invalidIntervalsAreDiscarded() {
        val value = PlaybackMetadata.parse(JSONObject("""
            {"intro":{"startMs":90000,"endMs":1000},"outro":{"startMs":-1,"endMs":2000}}
        """))
        assertNull(value.intro)
        assertNull(value.outro)
    }
    @Test fun skipOnlyWithinValidIntervalAndDuration() {
        val interval = PlaybackMetadata.Interval(1000, 90000)
        assertEquals(90000L, interval.target(1500, 120000))
        assertNull(interval.target(0, 120000))
        assertNull(interval.target(90000, 120000))
        assertNull(interval.target(1500, 80000))
        assertNull(interval.target(1500, -1))
    }
}
