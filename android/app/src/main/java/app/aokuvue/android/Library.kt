package app.aokuvue.android

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Library(context: Context) {
    private val prefs = context.getSharedPreferences("aokuvue_library", Context.MODE_PRIVATE)
    data class Entry(val media: MediaTitle, val progress: Int)
    fun entries(): List<Entry> {
        val array = runCatching { JSONArray(prefs.getString("entries", "[]") ?: "[]") }.getOrElse { JSONArray() }
        return (0 until array.length()).mapNotNull { i ->
            runCatching {
                val item = array.getJSONObject(i)
                Entry(MediaTitle.fromSaved(item.getJSONObject("media")), item.optInt("progress").coerceAtLeast(0))
            }.getOrNull()
        }
    }
    fun get(id: Int) = entries().firstOrNull { it.media.id == id }
    fun save(media: MediaTitle, progress: Int = 0) = synchronized(lock) {
        val maximum = if (media.count > 0) media.count else Int.MAX_VALUE
        write(entries().filterNot { it.media.id == media.id } + Entry(media, progress.coerceIn(0, maximum)))
    }
    fun remove(id: Int) = synchronized(lock) { write(entries().filterNot { it.media.id == id }) }
    fun mergeRemote(remote: List<AniListAccount.RemoteEntry>): Int = synchronized(lock) {
        val merged = entries().associateBy { it.media.id }.toMutableMap()
        remote.forEach { entry ->
            val prior = merged[entry.media.id]
            merged[entry.media.id] = Entry(entry.media, ProgressMerge.highest(prior?.progress ?: 0, entry.progress))
        }
        write(merged.values.toList())
        remote.size
    }
    companion object { private val lock = Any() }
    private fun write(entries: List<Entry>) {
        val array = JSONArray()
        entries.forEach { array.put(JSONObject().put("media", it.media.json()).put("progress", it.progress)) }
        prefs.edit().putString("entries", array.toString()).apply()
    }
}
