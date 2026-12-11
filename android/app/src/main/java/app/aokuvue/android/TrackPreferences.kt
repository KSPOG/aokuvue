package app.aokuvue.android

import android.content.Context
import org.json.JSONObject

/** Exact track preferences are scoped to a series, stream and track type. */
internal class TrackPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("exact_tracks", Context.MODE_PRIVATE)

    data class Choice(val index: Int, val signature: String)

    private fun key(id: Int, type: Int) = "track_${id}_${type}"

    fun save(id: Int, type: Int, scope: String, choice: Choice) {
        require(id > 0 && scope.isNotBlank() && choice.index >= 0)
        prefs.edit().putString(key(id, type), JSONObject()
            .put("scope", scope).put("index", choice.index)
            .put("signature", choice.signature).toString()).apply()
    }

    fun load(id: Int, type: Int, scope: String): Choice? = runCatching {
        val value = JSONObject(prefs.getString(key(id, type), "{}").orEmpty())
        if (value.optString("scope") != scope) null
        else Choice(value.getInt("index"), value.getString("signature")).takeIf { it.index >= 0 }
    }.getOrNull()

    fun clear(id: Int, type: Int) {
        prefs.edit().remove(key(id, type)).apply()
    }

    fun clearAll(id: Int) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("track_${id}_") }.forEach { editor.remove(it) }
        editor.apply()
    }

    companion object {
        fun resolve(choice: Choice, signatures: List<String>): Int? {
            // Prefer a unique fingerprint, never blindly reuse a reordered index.
            val matching = signatures.indices.filter { signatures[it] == choice.signature }
            return matching.singleOrNull()
        }
    }
}
