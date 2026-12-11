package app.aokuvue.android

import java.net.URI
import org.junit.Assert.*
import org.junit.Test

class ProviderRedirectTest {
    private val base = URI("https://example.org/filter/")
    private val host = "example.org"
    @Test fun resolvesRelativeAndAbsoluteRedirects() {
        for (code in listOf(301, 302, 303, 307, 308)) {
            assertEquals(URI("https://example.org/search?q=test"),
                ProviderRedirect.next(base, code, "/search?q=test", host, setOf(base)))
        }
        assertEquals(URI("https://example.org/next"),
            ProviderRedirect.next(base, 301, "https://example.org/next", host, setOf(base)))
    }
    @Test fun rejectsUnsafeOrigins() {
        for (url in listOf("http://example.org/next", "https://other.example/next",
            "https://user@example.org/next", "https://example.org:8443/next", "//other.example/next")) {
            assertTrue(url, runCatching { ProviderRedirect.next(base, 301, url, host, setOf(base)) }.isFailure)
        }
    }
    @Test fun rejectsLoopsAndMissingLocations() {
        assertTrue(runCatching { ProviderRedirect.next(base, 301, base.toString(), host, setOf(base)) }.isFailure)
        assertTrue(runCatching { ProviderRedirect.next(base, 301, null, host, setOf(base)) }.isFailure)
    }
    @Test fun enforcesHopLimit() {
        val visited = (0..5).map { URI("https://example.org/$it") }.toSet()
        assertTrue(runCatching { ProviderRedirect.next(base, 302, "/next", host, visited) }.isFailure)
    }
}
