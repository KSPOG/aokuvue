package app.aokuvue.android

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class StreamFormatTest {
    @Test fun declaredFormatsSupportExtensionlessMedia() {
        val url = "https://example.org/manifest?token=sample"
        assertEquals("application/x-mpegURL", StreamFormat.resolve(url, "hls"))
        assertEquals("application/dash+xml", StreamFormat.resolve(url, "DASH"))
        assertTrue(ProviderPlayback.isDirect(url, "application/vnd.apple.mpegurl"))
        assertFalse(ProviderPlayback.isDirect(url))
    }

    @Test fun suffixInferenceIgnoresQueryAndRejectsUnsupportedHints() {
        assertEquals("video/webm", StreamFormat.resolve("https://example.org/a.WEBM?x=1", null))
        assertEquals("application/x-mpegURL", StreamFormat.resolve("https://example.org/a.m3u8", "unknown"))
        assertNull(StreamFormat.resolve("https://example.org/embed", "text/html"))
        assertFalse(ProviderPlayback.isDirect("http://example.org/manifest", "hls"))
    }

    @Test fun declaredMetadataSurvivesSerialization() {
        val payload = JSONObject().put("url", "https://example.org/manifest").put("mimeType", "dash")
        val resolved = AnikotoSource.parseResolved(payload)
        assertEquals("application/dash+xml", resolved.metadata.mimeType)
        assertEquals(resolved.metadata, PlaybackMetadata.parse(resolved.metadata.json()))
    }
}
