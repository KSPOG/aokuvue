package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import org.json.JSONException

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

    @Test fun timeoutIsDistinguishedFromGenericNetworkFailure() {
        assertEquals(ProviderFailure.TIMEOUT, ProviderFailure.classify(SocketTimeoutException()))
        assertEquals(ProviderFailure.NETWORK, ProviderFailure.classify(UnknownHostException()))
        assertEquals(ProviderFailure.NETWORK, ProviderFailure.classify(IOException()))
    }

    @Test fun securityFailuresAreNotReportedAsGenericNetworkFailures() {
        assertEquals(ProviderFailure.SECURITY, ProviderFailure.classify(SSLException("TLS rejected")))
        assertEquals(ProviderFailure.SECURITY, ProviderFailure.classify(SecurityException()))
    }

    @Test fun malformedResponsesHaveDedicatedFailureCategory() {
        assertEquals(ProviderFailure.INVALID_RESPONSE, ProviderFailure.classify(JSONException("Invalid JSON")))
        assertEquals(ProviderFailure.INVALID_RESPONSE, ProviderFailure.classify(IllegalArgumentException()))
    }

    @Test fun unsupportedOperationsAndUnknownFailuresRemainDistinct() {
        assertEquals(ProviderFailure.UNSUPPORTED, ProviderFailure.classify(UnsupportedOperationException()))
        assertEquals(ProviderFailure.UNKNOWN, ProviderFailure.classify(IllegalStateException()))
    }

    @Test fun failureLabelsDoNotExposeRequestCredentials() {
        val sensitive = "https://example.org/catalog?token=fixture-secret"
        val failures = listOf(
            SocketTimeoutException(sensitive),
            IOException(sensitive),
            SSLException(sensitive),
            SecurityException(sensitive),
            JSONException(sensitive),
            IllegalArgumentException(sensitive),
            UnsupportedOperationException(sensitive),
            IllegalStateException(sensitive)
        )
        failures.forEach { error ->
            val failure = ProviderFailure.classify(error)
            assertFalse(failure.label.contains("fixture-secret"))
            assertFalse(failure.label.contains("https://"))
            assertTrue(failure.label.isNotBlank())
        }
    }

    @Test fun healthFreshnessBoundaryIsDeterministic() {
        val reading = SourceHealth.Reading(true, 1000)
        assertEquals(SourceHealth.Companion.State.REACHABLE,
            SourceHealth.state(reading, 1000 + SourceHealth.FRESH_MS - 1))
        assertEquals(SourceHealth.Companion.State.STALE,
            SourceHealth.state(reading, 1000 + SourceHealth.FRESH_MS))
    }
}
