package app.aokuvue.android

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Library(context: Context) {
    private val app = context.applicationContext
    private val prefs = context.getSharedPreferences("aokuvue_library", Context.MODE_PRIVATE)
    data class Entry(val media: MediaTitle, val progress: Int, val status: ListStatus? = null)
    fun entries(): List<Entry> {
        val array = runCatching { JSONArray(prefs.getString("entries", "[]") ?: "[]") }.getOrElse { JSONArray() }
        return (0 until array.length()).mapNotNull { i ->
            runCatching {
                val item = array.getJSONObject(i)
                Entry(MediaTitle.fromSaved(item.getJSONObject("media")), item.optInt("progress").coerceAtLeast(0), ListStatus.parse(item.optString("status")))
            }.getOrNull()
        }
    }
    fun get(id: Int) = entries().firstOrNull { it.media.id == id }
    fun save(media: MediaTitle, progress: Int = 0) = synchronized(lock) {
        if (SyncQueue(app).isDeleted(AccountToken(app).userId(), media.id)) return@synchronized
        val maximum = if (media.count > 0) media.count else Int.MAX_VALUE
        val entries = entries()
        write(entries.filterNot { it.media.id == media.id } + Entry(media, progress.coerceIn(0, maximum), entries.firstOrNull { it.media.id == media.id }?.status))
    }
    fun setStatus(media: MediaTitle, status: ListStatus) = synchronized(lock) {
        if (SyncQueue(app).isDeleted(AccountToken(app).userId(), media.id)) return@synchronized
        val entries = entries()
        val previous = entries.firstOrNull { it.media.id == media.id }
        write(entries.filterNot { it.media.id == media.id } + Entry(media, previous?.progress ?: 0, status))
    }
    fun remove(id: Int) = synchronized(lock) { write(entries().filterNot { it.media.id == id }) }
    fun mergeRemote(remote: List<AniListAccount.RemoteEntry>, pendingStatuses: Map<Int, ListStatus> = emptyMap(), pendingProgress: Map<Int, Int> = emptyMap(), hiddenIds: Set<Int> = emptySet(), automaticProgress: Map<Int, Int> = emptyMap()): Int = synchronized(lock) {
        val merged = entries().filterNot { it.media.id in hiddenIds }.associateBy { it.media.id }.toMutableMap()
        remote.filterNot { it.media.id in hiddenIds }.forEach { entry ->
            val prior = merged[entry.media.id]
            merged[entry.media.id] = Entry(entry.media, ProgressMerge.reconcile(maxOf(prior?.progress ?: 0, automaticProgress[entry.media.id] ?: 0), entry.progress, pendingProgress[entry.media.id]), pendingStatuses[entry.media.id] ?: ListStatus.parse(entry.status) ?: prior?.status)
        }
        write(merged.values.toList())
        remote.count { it.media.id !in hiddenIds }
    }
    companion object { private val lock = Any() }
    private fun write(entries: List<Entry>) {
        val array = JSONArray()
        entries.forEach { array.put(JSONObject().put("media", it.media.json()).put("progress", it.progress).put("status", it.status?.name)) }
        prefs.edit().putString("entries", array.toString()).apply()
    }
}
