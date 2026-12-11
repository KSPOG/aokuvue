package app.aokuvue.android

import android.content.Context

class AppearancePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    fun startupScreen(): String = validScreen(prefs.getString("startup_screen", null))
    fun compactCards(): Boolean = prefs.getBoolean("compact_cards", false)
    fun save(screen: String, compact: Boolean) {
        prefs.edit().putString("startup_screen", validScreen(screen))
            .putBoolean("compact_cards", compact).apply()
    }

    companion object {
        val screens = listOf("ANIME", "MANGA", "LIBRARY", "SETTINGS")
        fun validScreen(screen: String?): String = screen?.takeIf { it in screens } ?: "ANIME"
        fun columns(widthDp: Int, compact: Boolean): Int =
            (widthDp / if (compact) 120 else 170).coerceIn(2, if (compact) 8 else 6)
        fun coverHeight(compact: Boolean): Int = if (compact) 132 else 180
    }
}
