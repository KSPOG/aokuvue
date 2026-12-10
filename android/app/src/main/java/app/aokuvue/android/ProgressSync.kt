package app.aokuvue.android

import android.content.Context
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

object ProgressSync {
    private val worker = Executors.newSingleThreadExecutor()
    private val scheduled = AtomicBoolean(false)
    fun completed(context: Context, media: MediaTitle, progress: Int) {
        if (progress <= 0) return
        val app = context.applicationContext
        val vault = AccountToken(app)
        if (!vault.autoSync() || vault.userId() <= 0) return
        val account = vault.userId()
        worker.execute {
            if (!vault.autoSync() || vault.userId() != account) return@execute
            runCatching { SyncQueue(app).enqueue(account, media.id, progress) }
                .onSuccess { drain(app) }
                .onFailure { notifyFailure(app, "Could not queue AniList progress. Local library retained.") }
        }
    }
    fun retry(context: Context) {
        val app = context.applicationContext
        if (!scheduled.compareAndSet(false, true)) return
        worker.execute {
            try { drain(app) } finally { scheduled.set(false) }
        }
    }
    private fun drain(app: Context) {
        val vault = AccountToken(app)
        val account = vault.userId()
        if (!vault.autoSync() || account <= 0) return
        val queue = SyncQueue(app)
        val pending = queue.entries(account)
        if (pending.isEmpty()) return
        val token = vault.read() ?: return
        val result = runCatching {
            val api = AniListAccount(token)
            check(api.viewer().id == account) { "Account changed" }
            for (entry in pending) {
                if (!vault.autoSync() || vault.userId() != account) break
                api.pushProgress(account, entry.mediaId, entry.progress)
                queue.acknowledge(account, entry)
            }
        }
        if (result.isFailure) notifyFailure(app, "AniList sync paused. Pending progress will be retried.")
    }
    private fun notifyFailure(app: Context, message: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(app, message, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
