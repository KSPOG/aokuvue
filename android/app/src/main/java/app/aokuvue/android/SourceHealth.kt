package app.aokuvue.android

import android.content.Context
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import javax.net.ssl.SSLException
import org.json.JSONException

enum class ProviderFailure(val label: String) {
    TIMEOUT("Provider request timed out"),
    NETWORK("Provider network request failed"),
    SECURITY("Provider connection rejected"),
    INVALID_RESPONSE("Invalid provider response"),
    UNSUPPORTED("Unsupported provider operation"),
    UNKNOWN("Provider operation failed");

    companion object {
        fun classify(error: Throwable): ProviderFailure = when (error) {
            is SocketTimeoutException -> TIMEOUT
            is SSLException, is SecurityException -> SECURITY
            is UnknownHostException, is IOException -> NETWORK
            is JSONException, is IllegalArgumentException -> INVALID_RESPONSE
            is UnsupportedOperationException -> UNSUPPORTED
            else -> UNKNOWN
        }
    }
}

/** Catalog health and operation health remain independent. No URLs or credentials are persisted. */
class SourceHealth(context: Context) {
    private val prefs = context.getSharedPreferences("source_health", Context.MODE_PRIVATE)

    enum class Source(val label: String) { ANILIST("AniList"), ANIKOTO("Anikoto"), MANGADEX("MangaDex") }
    data class Reading(val successful: Boolean, val checkedAt: Long)
    data class OperationReading(val reading: Reading, val failure: ProviderFailure?)

    fun record(source: Source, successful: Boolean) {
        prefs.edit().putBoolean(source.name + "_ok", successful)
            .putLong(source.name + "_at", System.currentTimeMillis()).apply()
    }

    fun reading(source: Source): Reading? {
        val at = prefs.getLong(source.name + "_at", 0L)
        return if (at > 0) Reading(prefs.getBoolean(source.name + "_ok", false), at) else null
    }

    private fun operationKey(sourceId: String, operation: ProviderOperation): String {
        require(sourceId.matches(Regex("[a-z][a-z0-9_-]*")))
        return "operation_" + sourceId + "_" + operation.name
    }

    fun recordOperation(sourceId: String, operation: ProviderOperation, successful: Boolean,
                        failure: ProviderFailure? = null) {
        val key = operationKey(sourceId, operation)
        val editor = prefs.edit().putBoolean(key + "_ok", successful)
            .putLong(key + "_at", System.currentTimeMillis())
        if (successful) editor.remove(key + "_failure")
        else editor.putString(key + "_failure", (failure ?: ProviderFailure.UNKNOWN).name)
        editor.apply()
    }

    fun operationReading(sourceId: String, operation: ProviderOperation): OperationReading? {
        val key = operationKey(sourceId, operation)
        val at = prefs.getLong(key + "_at", 0L)
        if (at <= 0L) return null
        val successful = prefs.getBoolean(key + "_ok", false)
        val failure = if (successful) null else ProviderFailure.values().firstOrNull {
            it.name == prefs.getString(key + "_failure", null)
        } ?: ProviderFailure.UNKNOWN
        return OperationReading(Reading(successful, at), failure)
    }

    /** Observe actual execution without retrying, swallowing failures or altering the result. */
    fun <T> observe(sourceId: String, operation: ProviderOperation, execute: () -> T): T {
        operationKey(sourceId, operation)
        val result = try {
            execute()
        } catch (error: CancellationException) {
            throw error
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw error
        } catch (error: Exception) {
            recordOperation(sourceId, operation, false, ProviderFailure.classify(error))
            throw error
        }
        recordOperation(sourceId, operation, true)
        return result
    }

    companion object {
        const val FRESH_MS = 15 * 60 * 1000L
        enum class State(val label: String) {
            UNKNOWN("Not checked"), STALE("Last check expired"), REACHABLE("Last request succeeded"), FAILED("Last request failed")
        }
        fun state(reading: Reading?, now: Long): State = when {
            reading == null -> State.UNKNOWN
            now < reading.checkedAt || now - reading.checkedAt >= FRESH_MS -> State.STALE
            reading.successful -> State.REACHABLE
            else -> State.FAILED
        }
    }
}
