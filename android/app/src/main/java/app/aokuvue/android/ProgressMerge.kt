package app.aokuvue.android

/** A refresh must never decrease local progress or implicitly remove local-only titles. */
object ProgressMerge {
    fun reconcile(local: Int, remote: Int, pending: Int?): Int = pending?.coerceAtLeast(0) ?: highest(local, remote)
    fun highest(local: Int, remote: Int): Int = maxOf(0, local, remote)
    fun due(now: Long, last: Long): Boolean = last <= 0L || now < last || now - last >= 900_000L
}
