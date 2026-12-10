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
    fun clear(account: Int) = synchronized(lock) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("progress_" + account + "_") }.forEach { editor.remove(it) }
        editor.commit()
    }
    companion object { private val lock = Any() }
}
