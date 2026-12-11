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
        val session = vault.session() ?: return
        // Persist under the same session guard as remote acknowledgements.
        runCatching { vault.whileCurrent(session) {
            if (vault.autoSync()) SyncQueue(app).enqueue(session.account, media.id, progress)
        } }
            .onSuccess { worker.execute { drain(app) } }
            .onFailure { notifyFailure(app, "Could not queue AniList progress. Local library retained.") }
    }
    fun deleteTitle(context: Context, mediaId: Int) {
        val app = context.applicationContext
        val vault = AccountToken(app)
        val session = vault.session() ?: error("Connect AniList first")
        vault.whileCurrent(session) {
            SyncQueue(app).enqueueDeletion(session.account, mediaId)
            Library(app).remove(mediaId)
        }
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
        if (upload) {
            val session = vault.session() ?: error("Connect AniList first")
            vault.whileCurrent(session) {
                SyncQueue(app).enqueueManual(session.account, media.id, progress)
                Library(app).save(media, progress)
            }
        } else Library(app).save(media, progress)
        if (upload) worker.execute { drain(app) }
    }
    fun changeStatus(context: Context, media: MediaTitle, status: ListStatus, upload: Boolean) {
        val app = context.applicationContext
        val vault = AccountToken(app)
        if (upload) {
            val session = vault.session() ?: error("Connect AniList first")
            vault.whileCurrent(session) {
                SyncQueue(app).enqueueStatus(session.account, media.id, status)
                Library(app).setStatus(media, status)
            }
        } else Library(app).setStatus(media, status)
        if (upload) worker.execute { drain(app) }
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
                val session = vault.session() ?: error("Connect AniList first.")
                val account = session.account
                drain(app, session)
                check(vault.isCurrent(session)) { "Account changed" }
                pull(app, true, session) ?: error("Account unavailable")
                vault.whileCurrent(session) { SyncQueue(app).pendingCount(account) }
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
    private fun pull(app: Context, force: Boolean, expected: AccountToken.Session? = null): Int? {
        val vault = AccountToken(app)
        val session = expected ?: vault.session() ?: return null
        val account = session.account
        if (!vault.isCurrent(session) || (!force && !vault.autoImport())) return null
        if (!force && !ProgressMerge.due(System.currentTimeMillis(), vault.lastImport())) return null
        val token = session.token
        val result = runCatching {
            val api = AniListAccount(token)
            check(api.viewer().id == account) { "Account changed" }
            val remote = api.collection(account, "ANIME") + api.collection(account, "MANGA")
            vault.whileCurrent(session) {
                check(force || vault.autoImport()) { "Sync setting changed" }
                val pending = SyncQueue(app).snapshot(account)
                val count = Library(app).mergeRemote(remote, pending.statuses, pending.exactProgress, pending.hiddenIds, pending.automaticProgress)
                vault.markImport(System.currentTimeMillis())
                count
            }
        }
        if (force) return result.getOrThrow()
        if (result.isFailure) notifyFailure(app, "AniList library refresh failed. Local progress retained.")
        return result.getOrNull()
    }
    private fun drain(app: Context, expected: AccountToken.Session? = null) {
        val vault = AccountToken(app)
        val session = expected ?: vault.session() ?: return
        if (!vault.isCurrent(session)) return
        val account = session.account
        val queue = SyncQueue(app)
        val pending = if (vault.autoSync()) queue.entries(account) else emptyList()
        val statuses = queue.statuses(account)
        val manual = queue.manualEntries(account)
        val deletions = queue.deletions(account)
        if (pending.isEmpty() && statuses.isEmpty() && manual.isEmpty() && deletions.isEmpty()) return
        val token = session.token
        val result = runCatching {
            val api = AniListAccount(token)
            check(api.viewer().id == account) { "Account changed" }
            for (entry in deletions) {
                if (!vault.isCurrent(session)) return@runCatching
                if (!queue.deletions(account).contains(entry)) continue
                api.deleteEntry(account, entry.mediaId)
                vault.whileCurrent(session) { queue.acknowledgeDeletion(account, entry) }
            }
            for (entry in statuses) {
                if (!vault.isCurrent(session)) return@runCatching
                if (queue.isDeleted(account, entry.mediaId) || !queue.statuses(account).contains(entry)) continue
                api.pushStatus(entry.mediaId, entry.status)
                vault.whileCurrent(session) { queue.acknowledgeStatus(account, entry) }
            }
            for (entry in manual) {
                if (!vault.isCurrent(session)) return@runCatching
                if (queue.isDeleted(account, entry.mediaId) || !queue.manualEntries(account).contains(entry)) continue
                api.pushExactProgress(account, entry.mediaId, entry.progress)
                vault.whileCurrent(session) { queue.acknowledgeManual(account, entry) }
            }
            for (entry in pending) {
                if (!vault.autoSync() || !vault.isCurrent(session)) break
                if (queue.isDeleted(account, entry.mediaId) || !queue.entries(account).contains(entry) || queue.manualEntries(account).any { it.mediaId == entry.mediaId }) continue
                api.pushProgress(account, entry.mediaId, entry.progress)
                vault.whileCurrent(session) { queue.acknowledge(account, entry) }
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
