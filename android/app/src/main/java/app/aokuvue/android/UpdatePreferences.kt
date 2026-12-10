package app.aokuvue.android

import android.content.Context

/** Foreground-only update policy; no background jobs or notification permissions. */
object UpdatePolicy {
    const val CHECK_INTERVAL = 24 * 60 * 60 * 1000L
    const val FAILURE_INTERVAL = 60 * 60 * 1000L

    fun due(now: Long, lastAttempt: Long, lastSucceeded: Boolean): Boolean {
        if (lastAttempt <= 0L || now < lastAttempt) return true
        return now - lastAttempt >= if (lastSucceeded) CHECK_INTERVAL else FAILURE_INTERVAL
    }

    fun shouldPrompt(version: String, dismissedVersion: String): Boolean = version != dismissedVersion
}

class UpdatePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("android_updates", Context.MODE_PRIVATE)
    fun enabled(): Boolean = prefs.getBoolean("automatic", false)
    fun setEnabled(enabled: Boolean) { prefs.edit().putBoolean("automatic", enabled).apply() }
    fun due(now: Long): Boolean = UpdatePolicy.due(now, prefs.getLong("lastAttempt", 0L), prefs.getBoolean("lastSucceeded", false))
    fun recordAttempt(now: Long) {
        prefs.edit().putLong("lastAttempt", now).putBoolean("lastSucceeded", false).apply()
    }
    fun recordSuccess() { prefs.edit().putBoolean("lastSucceeded", true).apply() }
    fun shouldPrompt(version: String): Boolean = UpdatePolicy.shouldPrompt(version, prefs.getString("dismissedVersion", "").orEmpty())
    fun dismiss(version: String) { prefs.edit().putString("dismissedVersion", version).apply() }
}
