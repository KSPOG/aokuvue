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
        // Persist before returning so process death cannot lose an accepted completion.
        runCatching { SyncQueue(app).enqueue(account, media.id, progress) }
            .onSuccess { worker.execute { drain(app) } }
            .onFailure { notifyFailure(app, "Could not queue AniList progress. Local library retained.") }
    }
    fun deleteTitle(context: Context, mediaId: Int) {
        val app = context.applicationContext
        val vault = AccountToken(app)
        val account = vault.userId()
        check(account > 0 && vault.read() != null) { "Connect AniList first" }
        SyncQueue(app).enqueueDeletion(account, mediaId)
        Library(app).remove(mediaId)
        worker.execute { drain(app) }
    }
    fun restoreTitle(context: Context, media: MediaTitle) {
        val account = AccountToken(context).userId()
        if (account > 0) SyncQueue(context).restore(account, media.id)
        Library(context).save(media)
    }
    fun changeProgress(context: Context, media: MediaTitle, progress: Int, upload: Boolean) {
        require(progress >= 0 && (media.count <= 0 || progress <= media.count))
        val app = context.applicationContext
        val vault = AccountToken(app)
        val account = vault.userId()
        if (upload) {
            check(account > 0 && vault.read() != null) { "Connect AniList first" }
            SyncQueue(app).enqueueManual(account, media.id, progress)
        }
        Library(app).save(media, progress)
        if (upload) worker.execute { drain(app) }
    }
    fun changeStatus(context: Context, media: MediaTitle, status: ListStatus, upload: Boolean) {
        val app = context.applicationContext
        val vault = AccountToken(app)
        val account = vault.userId()
        if (upload) {
            check(account > 0 && vault.read() != null) { "Connect AniList first" }
            SyncQueue(app).enqueueStatus(account, media.id, status)
        }
        Library(app).setStatus(media, status)
        if (upload && account > 0) worker.execute { drain(app) }
    }
    fun retry(context: Context) {
        val app = context.applicationContext
        if (!scheduled.compareAndSet(false, true)) return
        worker.execute {
            try { drain(app); pull(app, false) } finally { scheduled.set(false) }
        }
    }
    fun syncNow(context: Context, callback: (Result<Int>) -> Unit) {
        val app = context.applicationContext
        worker.execute {
            val result = runCatching {
                val vault = AccountToken(app)
                val account = vault.userId()
                check(account > 0 && vault.read() != null) { "Connect AniList first." }
                drain(app)
                check(vault.userId() == account) { "Account changed" }
                val remaining = SyncQueue(app).snapshot(account)
                val pending = remaining.statuses.size + remaining.exactProgress.size +
                    SyncQueue(app).deletions(account).size + remaining.automaticProgress.size
                pull(app, true) ?: error("Account unavailable")
                pending
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post { callback(result) }
        }
    }

    fun refreshLibrary(context: Context, callback: (Result<Int>) -> Unit) {
        val app = context.applicationContext
        worker.execute {
            val result = runCatching { pull(app, true) ?: error("Connect AniList first.") }
            android.os.Handler(android.os.Looper.getMainLooper()).post { callback(result) }
        }
    }
    private fun pull(app: Context, force: Boolean): Int? {
        val vault = AccountToken(app)
        val account = vault.userId()
        if (account <= 0 || (!force && !vault.autoImport())) return null
        if (!force && !ProgressMerge.due(System.currentTimeMillis(), vault.lastImport())) return null
        val token = vault.read() ?: return null
        val result = runCatching {
            val api = AniListAccount(token)
            check(api.viewer().id == account) { "Account changed" }
            val remote = api.collection(account, "ANIME") + api.collection(account, "MANGA")
            check(vault.userId() == account && vault.read() == token && (force || vault.autoImport())) { "Account or sync setting changed" }
            val pending = SyncQueue(app).snapshot(account)
            val count = Library(app).mergeRemote(remote, pending.statuses, pending.exactProgress, pending.hiddenIds, pending.automaticProgress)
            vault.markImport(System.currentTimeMillis())
            count
        }
        if (force) return result.getOrThrow()
        if (result.isFailure) notifyFailure(app, "AniList library refresh failed. Local progress retained.")
        return result.getOrNull()
    }
    private fun drain(app: Context) {
        val vault = AccountToken(app)
        val account = vault.userId()
        if (account <= 0) return
        val queue = SyncQueue(app)
        val pending = if (vault.autoSync()) queue.entries(account) else emptyList()
        val statuses = queue.statuses(account)
        val manual = queue.manualEntries(account)
        val deletions = queue.deletions(account)
        if (pending.isEmpty() && statuses.isEmpty() && manual.isEmpty() && deletions.isEmpty()) return
        val token = vault.read() ?: return
        val result = runCatching {
            val api = AniListAccount(token)
            check(api.viewer().id == account) { "Account changed" }
            for (entry in deletions) {
                if (vault.userId() != account || vault.read() != token) return@runCatching
                if (!queue.deletions(account).contains(entry)) continue
                api.deleteEntry(account, entry.mediaId)
                queue.acknowledgeDeletion(account, entry)
            }
            for (entry in statuses) {
                if (vault.userId() != account || vault.read() != token) return@runCatching
                if (queue.isDeleted(account, entry.mediaId) || !queue.statuses(account).contains(entry)) continue
                api.pushStatus(entry.mediaId, entry.status)
                queue.acknowledgeStatus(account, entry)
            }
            for (entry in manual) {
                if (vault.userId() != account || vault.read() != token) return@runCatching
                if (queue.isDeleted(account, entry.mediaId) || !queue.manualEntries(account).contains(entry)) continue
                api.pushExactProgress(account, entry.mediaId, entry.progress)
                queue.acknowledgeManual(account, entry)
            }
            for (entry in pending) {
                if (!vault.autoSync() || vault.userId() != account || vault.read() != token) break
                if (queue.isDeleted(account, entry.mediaId) || !queue.entries(account).contains(entry) || queue.manualEntries(account).any { it.mediaId == entry.mediaId }) continue
                api.pushProgress(account, entry.mediaId, entry.progress)
                queue.acknowledge(account, entry)
            }
        }
        if (result.isFailure) notifyFailure(app, "AniList sync paused. Pending changes will be retried.")
    }
    private fun notifyFailure(app: Context, message: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(app, message, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
