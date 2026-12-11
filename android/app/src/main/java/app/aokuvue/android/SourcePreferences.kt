package app.aokuvue.android

import android.content.Context

/** Explicit per-title source preference. Never automatically selects a different provider. */
class SourcePreferences(context: Context, private val directory: SourceDirectory = SourceDirectory()) {
    private val prefs = context.getSharedPreferences("source_preferences", Context.MODE_PRIVATE)

    fun preferred(mediaId: Int, kind: SourceKind, endpoint: String?): SourceDescriptor? =
        eligible(directory, kind, endpoint).firstOrNull { it.id == prefs.getString("source_" + mediaId, null) }

    fun set(mediaId: Int, kind: SourceKind, endpoint: String?, id: String?) {
        require(mediaId > 0)
        require(id == null || eligible(directory, kind, endpoint).any { it.id == id })
        val editor = prefs.edit()
        if (id == null) editor.remove("source_" + mediaId) else editor.putString("source_" + mediaId, id)
        editor.apply()
    }

    fun crossProviderFallback(mediaId: Int): Boolean = prefs.getBoolean("fallback_" + mediaId, false)
    fun setCrossProviderFallback(mediaId: Int, enabled: Boolean) {
        require(mediaId > 0)
        prefs.edit().putBoolean("fallback_" + mediaId, enabled).apply()
    }

    companion object {
        fun eligible(directory: SourceDirectory, kind: SourceKind, endpoint: String?): List<SourceDescriptor> =
            directory.native(kind, endpoint).filter { ProviderExecution().supports(it) }
    }
}
