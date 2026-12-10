package app.aokuvue.android

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Recent activity, separate from completed library progress. Does not persist stream credentials. */
class History(context: Context) {
    private val prefs = context.getSharedPreferences("activity_history", Context.MODE_PRIVATE)
    data class Entry(val media: MediaTitle, val number: Int, val label: String,
        val chapterId: String, val position: Long, val duration: Long, val completed: Boolean, val updated: Long)
    fun entries(): List<Entry> {
        val array = runCatching { JSONArray(prefs.getString("entries", "[]") ?: "[]") }.getOrElse { JSONArray() }
        return (0 until array.length()).mapNotNull { i ->
            runCatching {
                val o = array.getJSONObject(i)
                Entry(MediaTitle.fromSaved(o.getJSONObject("media")), o.getInt("number"), o.optString("label"),
                    o.optString("chapterId"), o.optLong("position"), o.optLong("duration"), o.optBoolean("completed"), o.optLong("updated"))
            }.getOrNull()
        }.sortedByDescending { it.updated }
    }
    fun record(media: MediaTitle, number: Int, label: String, chapterId: String, position: Long, duration: Long, completed: Boolean) {
        val entry = Entry(media, number, label, chapterId, position.coerceAtLeast(0), duration.coerceAtLeast(0), completed, System.currentTimeMillis())
        val remaining = entries().filterNot { it.media.id == media.id && it.number == number && it.chapterId == chapterId && it.label == label }
        write((listOf(entry) + remaining).take(300))
    }
    fun recent(type: String): List<Entry> = entries().filter { it.media.type == type }.distinctBy { it.media.id }.filterNot { it.completed }
    fun clear() { prefs.edit().remove("entries").apply() }
    private fun write(entries: List<Entry>) {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(JSONObject().put("media", e.media.json()).put("number", e.number).put("label", e.label)
                .put("chapterId", e.chapterId).put("position", e.position).put("duration", e.duration)
                .put("completed", e.completed).put("updated", e.updated))
        }
        prefs.edit().putString("entries", array.toString()).apply()
    }
}
