package app.aokuvue.android

/** Watch completion is based on a known duration, never an unknown or invalid timeline. */
object WatchPolicy {
    fun reached(position: Long, duration: Long, percent: Int): Boolean =
        duration > 0 && position >= 0 && position.toDouble() / duration >= percent.coerceIn(50, 100) / 100.0

    fun seekInterval(seconds: Int): Long = seconds.coerceIn(5, 60) * 1000L
}
