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
    fun clear(account: Int) = synchronized(lock) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("progress_" + account + "_") || it.startsWith("status_" + account + "_") }.forEach { editor.remove(it) }
        editor.commit()
    }
    companion object { private val lock = Any() }
}
