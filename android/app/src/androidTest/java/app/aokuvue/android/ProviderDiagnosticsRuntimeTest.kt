package app.aokuvue.android

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.CancellationException

@RunWith(AndroidJUnit4::class)
class ProviderDiagnosticsRuntimeTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun withFixture(block: (SourceHealth, String) -> Unit) {
        val id = "fixture_" + UUID.randomUUID().toString().replace("-", "")
        val storage = context.getSharedPreferences("source_health", Context.MODE_PRIVATE)
        try {
            block(SourceHealth(context), id)
        } finally {
            val editor = storage.edit()
            storage.all.keys.filter { it.startsWith("operation_${id}_") }
                .forEach { editor.remove(it) }
            editor.commit()
        }
    }

    @Test fun operationOutcomesRemainIndependentAndPersistAcrossInstances() = withFixture { health, id ->
        assertNull(health.operationReading(id, ProviderOperation.SEARCH))
        assertNull(health.operationReading(id, ProviderOperation.RESOLVE))

        val result = health.observe(id, ProviderOperation.SEARCH) { listOf("Fixture") }
        assertEquals(listOf("Fixture"), result)
        health.recordOperation(id, ProviderOperation.RESOLVE, false, ProviderFailure.UNSUPPORTED)

        val reopened = SourceHealth(context)
        val search = reopened.operationReading(id, ProviderOperation.SEARCH)!!
        val resolve = reopened.operationReading(id, ProviderOperation.RESOLVE)!!
        assertTrue(search.reading.successful)
        assertNull(search.failure)
        assertFalse(resolve.reading.successful)
        assertEquals(ProviderFailure.UNSUPPORTED, resolve.failure)
        assertTrue(search.reading.checkedAt > 0L)
        assertTrue(resolve.reading.checkedAt > 0L)
        assertNull(reopened.operationReading(id, ProviderOperation.EPISODES))
    }

    @Test fun failurePreservesOriginalExceptionAndSuccessfulRetryClearsFailure() = withFixture { health, id ->
        val original = SocketTimeoutException("fixture-secret-token")
        try {
            health.observe<Unit>(id, ProviderOperation.CATALOG) { throw original }
            fail("Expected original provider exception")
        } catch (error: SocketTimeoutException) {
            assertSame(original, error)
        }

        val failed = health.operationReading(id, ProviderOperation.CATALOG)!!
        assertFalse(failed.reading.successful)
        assertEquals(ProviderFailure.TIMEOUT, failed.failure)
        val storage = context.getSharedPreferences("source_health", Context.MODE_PRIVATE)
        val recorded = storage.all.filterKeys { it.startsWith("operation_${id}_") }
        assertFalse(recorded.values.any { it.toString().contains("fixture-secret-token") })

        assertEquals("recovered", health.observe(id, ProviderOperation.CATALOG) { "recovered" })
        val recovered = SourceHealth(context).operationReading(id, ProviderOperation.CATALOG)!!
        assertTrue(recovered.reading.successful)
        assertNull(recovered.failure)
    }

    @Test fun cancellationDoesNotOverwritePriorProviderOutcome() = withFixture { health, id ->
        health.recordOperation(id, ProviderOperation.CHAPTERS, true)
        val previous = health.operationReading(id, ProviderOperation.CHAPTERS)
        val cancellation = CancellationException("Cancelled fixture")
        try {
            health.observe<Unit>(id, ProviderOperation.CHAPTERS) { throw cancellation }
            fail("Expected cancellation")
        } catch (error: CancellationException) {
            assertSame(cancellation, error)
        }
        assertEquals(previous, health.operationReading(id, ProviderOperation.CHAPTERS))
        assertNull(health.operationReading(id, ProviderOperation.PAGES))
    }
}
