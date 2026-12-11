package app.aokuvue.android

/** A different stream may have a different cut. Never infer alignment from a ratio. */
internal object RecoveryTimeline {
    fun resume(position: Long, previousDuration: Long, replacementDuration: Long): Long {
        if (position <= 0L || previousDuration <= 0L || replacementDuration <= 0L) return 0L
        // Allow small encoding/credits differences only; larger differences require manual seeking.
        if (kotlin.math.abs(previousDuration - replacementDuration) > 2000L) return 0L
        return position.coerceAtMost((replacementDuration - 1000L).coerceAtLeast(0L))
    }
}
