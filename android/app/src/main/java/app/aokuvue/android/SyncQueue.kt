package app.aokuvue.android

import android.content.Context
import org.json.JSONObject

/** Monotonic, account-scoped outbox; acknowledgements cannot erase newer progress. */
class SyncQueue(context: Context) {
    private val prefs = context.getSharedPreferences("anilist_outbox", Context.MODE_PRIVATE)
    data class Pending(val mediaId: Int, val progress: Int)
    private fun key(account: Int, media: Int) = "progress_" + account + "_" + media
    fun enqueue(account: Int, media: Int, progress: Int) = synchronized(lock) {
        require(account > 0 && media > 0 && progress > 0)
        if (isDeleted(account, media)) return@synchronized
        val manual = manualEntries(account).firstOrNull { it.mediaId == media }
        if (manual != null && progress <= manual.progress) return@synchronized
        val k = key(account, media)
        check(prefs.edit().putInt(k, maxOf(progress, prefs.getInt(k, 0))).commit()) { "Could not persist pending progress" }
    }
    fun entries(account: Int): List<Pending> = synchronized(lock) {
        val prefix = "progress_" + account + "_"
        prefs.all.mapNotNull { (k, value) ->
            if (!k.startsWith(prefix) || value !is Int || value <= 0) null
            else k.removePrefix(prefix).toIntOrNull()?.let { Pending(it, value) }
        }.sortedBy { it.mediaId }
    }
    fun acknowledge(account: Int, entry: Pending) = synchronized(lock) {
        val k = key(account, entry.mediaId)
        if (prefs.getInt(k, 0) <= entry.progress) prefs.edit().remove(k).commit()
    }
    data class PendingStatus(val mediaId: Int, val status: ListStatus, val revision: String)
    private fun statusKey(account: Int, media: Int) = "status_" + account + "_" + media
    fun enqueueStatus(account: Int, media: Int, status: ListStatus) = synchronized(lock) {
        require(account > 0 && media > 0)
        check(!isDeleted(account, media)) { "Deletion pending or confirmed; restore title first" }
        val value = JSONObject().put("status", status.name).put("revision", java.util.UUID.randomUUID().toString())
        check(prefs.edit().putString(statusKey(account, media), value.toString()).commit()) { "Could not persist pending status" }
    }
    fun statuses(account: Int): List<PendingStatus> = synchronized(lock) {
        val prefix = "status_" + account + "_"
        prefs.all.mapNotNull { (k, value) ->
            if (!k.startsWith(prefix) || value !is String) null
            else runCatching {
                val json = JSONObject(value)
                PendingStatus(k.removePrefix(prefix).toInt(), checkNotNull(ListStatus.parse(json.getString("status"))), json.getString("revision"))
            }.getOrNull()
        }.sortedBy { it.mediaId }
    }
    fun acknowledgeStatus(account: Int, entry: PendingStatus) = synchronized(lock) {
        if (statuses(account).any { it == entry }) prefs.edit().remove(statusKey(account, entry.mediaId)).commit()
    }
    data class ManualProgress(val mediaId: Int, val progress: Int, val revision: String)
    private fun manualKey(account: Int, media: Int) = "manual_" + account + "_" + media
    fun enqueueManual(account: Int, media: Int, progress: Int) = synchronized(lock) {
        require(account > 0 && media > 0 && progress >= 0)
        check(!isDeleted(account, media)) { "Deletion pending or confirmed; restore title first" }
        val value = JSONObject().put("progress", progress).put("revision", java.util.UUID.randomUUID().toString())
        check(prefs.edit().putString(manualKey(account, media), value.toString()).remove(key(account, media)).commit()) { "Could not persist manual progress" }
    }
    fun manualEntries(account: Int): List<ManualProgress> = synchronized(lock) {
        val prefix = "manual_" + account + "_"
        prefs.all.mapNotNull { (k, value) ->
            if (!k.startsWith(prefix) || value !is String) null
            else runCatching {
                val json = JSONObject(value)
                ManualProgress(k.removePrefix(prefix).toInt(), json.getInt("progress"), json.getString("revision"))
            }.getOrNull()?.takeIf { it.progress >= 0 }
        }.sortedBy { it.mediaId }
    }
    fun acknowledgeManual(account: Int, entry: ManualProgress) = synchronized(lock) {
        if (manualEntries(account).contains(entry)) prefs.edit().remove(manualKey(account, entry.mediaId)).commit()
    }
    data class PendingDeletion(val mediaId: Int, val revision: String)
    private fun deleteKey(account: Int, media: Int) = "delete_" + account + "_" + media
    private fun deletedKey(account: Int, media: Int) = "deleted_" + account + "_" + media
    fun isDeleted(account: Int, media: Int): Boolean = synchronized(lock) {
        prefs.contains(deleteKey(account, media)) || prefs.getBoolean(deletedKey(account, media), false)
    }
    fun enqueueDeletion(account: Int, media: Int) = synchronized(lock) {
        require(account > 0 && media > 0)
        check(prefs.edit().putString(deleteKey(account, media), java.util.UUID.randomUUID().toString())
            .remove(key(account, media)).remove(statusKey(account, media)).remove(manualKey(account, media)).commit()) { "Could not persist deletion" }
    }
    fun deletions(account: Int): List<PendingDeletion> = synchronized(lock) {
        val prefix = "delete_" + account + "_"
        prefs.all.mapNotNull { (k, value) ->
            if (!k.startsWith(prefix) || value !is String) null
            else k.removePrefix(prefix).toIntOrNull()?.let { PendingDeletion(it, value) }
        }.sortedBy { it.mediaId }
    }
    fun hiddenIds(account: Int): Set<Int> = synchronized(lock) {
        val prefix = "deleted_" + account + "_"
        deletions(account).map { it.mediaId }.toSet() + prefs.all.keys.mapNotNull {
            if (it.startsWith(prefix)) it.removePrefix(prefix).toIntOrNull() else null
        }
    }
    fun acknowledgeDeletion(account: Int, entry: PendingDeletion) = synchronized(lock) {
        if (deletions(account).contains(entry)) {
            check(prefs.edit().remove(deleteKey(account, entry.mediaId))
                .putBoolean(deletedKey(account, entry.mediaId), true).commit()) { "Could not acknowledge deletion" }
        }
    }
    fun restore(account: Int, media: Int) = synchronized(lock) {
        check(!prefs.contains(deleteKey(account, media))) { "Wait for pending deletion to finish before restoring" }
        check(prefs.edit().remove(deletedKey(account, media)).commit()) { "Could not restore title" }
    }
    fun clear(account: Int) = synchronized(lock) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("progress_" + account + "_") || it.startsWith("status_" + account + "_") || it.startsWith("manual_" + account + "_") || it.startsWith("delete_" + account + "_") || it.startsWith("deleted_" + account + "_") }.forEach { editor.remove(it) }
        editor.commit()
    }
    data class Snapshot(
        val statuses: Map<Int, ListStatus>,
        val exactProgress: Map<Int, Int>,
        val hiddenIds: Set<Int>,
        val automaticProgress: Map<Int, Int>
    )
    fun snapshot(account: Int): Snapshot = synchronized(lock) {
        Snapshot(statuses(account).associate { it.mediaId to it.status },
            manualEntries(account).associate { it.mediaId to it.progress },
            hiddenIds(account), entries(account).associate { it.mediaId to it.progress })
    }
    fun pendingCount(account: Int): Int = synchronized(lock) {
        statuses(account).size + manualEntries(account).size + deletions(account).size + entries(account).size
    }
    companion object { private val lock = Any() }
}
