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
    fun save(media: MediaTitle, progress: Int = 0) {
        val maximum = if (media.count > 0) media.count else Int.MAX_VALUE
        write(entries().filterNot { it.media.id == media.id } + Entry(media, progress.coerceIn(0, maximum)))
    }
    fun remove(id: Int) = write(entries().filterNot { it.media.id == id })
    private fun write(entries: List<Entry>) {
        val array = JSONArray()
        entries.forEach { array.put(JSONObject().put("media", it.media.json()).put("progress", it.progress)) }
        prefs.edit().putString("entries", array.toString()).apply()
    }
}
