package app.aokuvue.android

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ProviderMetadataTest {
    @Test fun directMediaCarriesExplicitMetadata() {
        val result = AnikotoSource.parseResolved(JSONObject("""{"url":"https://example.com/video.m3u8","subtitles":[{"url":"https://example.com/en.vtt","label":"English","language":"en"}],"intro":{"startMs":1000,"endMs":9000},"outro":{"startMs":20000,"endMs":25000}}"""))
        assertEquals("https://example.com/video.m3u8", result.url)
        assertEquals("en", result.metadata.subtitles.single().language)
        assertEquals(9000L, result.metadata.intro?.target(2000L, 30000L))
        assertEquals(25000L, result.metadata.outro?.target(22000L, 30000L))
        assertEquals(result.metadata, PlaybackMetadata.parse(result.metadata.json()))
    }

    @Test fun embeddedPagesDoNotCarryNativeMetadata() {
        val result = AnikotoSource.parseResolved(JSONObject("""{"url":"https://example.com/embed/42","intro":{"startMs":0,"endMs":2000}}"""))
        assertEquals(PlaybackMetadata(), result.metadata)
    }

    @Test fun invalidMetadataIsDiscarded() {
        val result = AnikotoSource.parseResolved(JSONObject("""{"url":"https://example.com/video.mp4","subtitles":[{"url":"http://example.com/en.vtt"}],"intro":{"startMs":9000,"endMs":1000}}"""))
        assertEquals(PlaybackMetadata(), result.metadata)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidStreamIsRejected() {
        AnikotoSource.parseResolved(JSONObject("""{"url":"http://example.com/video.mp4"}"""))
    }
}
