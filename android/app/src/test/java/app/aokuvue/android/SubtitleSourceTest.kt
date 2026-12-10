package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class SubtitleSourceTest {
    @Test fun recognizesSupportedFormatsWithQueryStrings() {
        assertEquals("text/vtt", SubtitleSource.mime("https://example.org/captions.VTT?token=fixture"))
        assertEquals("application/x-subrip", SubtitleSource.mime("https://example.org/captions.srt"))
        assertEquals("application/ttml+xml", SubtitleSource.mime("https://example.org/captions.ttml"))
    }
    @Test fun rejectsUnsupportedAndInsecureSources() {
        assertNull(SubtitleSource.mime("http://example.org/captions.vtt"))
        assertNull(SubtitleSource.mime("https://user@example.org/captions.srt"))
        assertNull(SubtitleSource.mime("https://example.org/video.mp4?file=captions.vtt"))
        assertNull(SubtitleSource.mime("not a url"))
    }
}
