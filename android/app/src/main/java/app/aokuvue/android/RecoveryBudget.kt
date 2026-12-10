package app.aokuvue.android

/** A bounded per-episode recovery budget; successful preparation does not reset it. */
class RecoveryBudget(private val limit: Int = 3) {
    private val attempts = mutableMapOf<Int, Int>()
    init { require(limit > 0) }

    fun claim(episode: Int): Boolean {
        val used = attempts[episode] ?: 0
        if (used >= limit) return false
        attempts[episode] = used + 1
        return true
    }

    fun reset(episode: Int) { attempts.remove(episode) }
    fun refund(episode: Int) {
        val used = attempts[episode] ?: return
        if (used <= 1) attempts.remove(episode) else attempts[episode] = used - 1
    }
    fun snapshot(): Map<Int, Int> = attempts.toMap()
    fun restore(values: Map<Int, Int>) {
        attempts.clear()
        values.forEach { (episode, used) ->
            if (episode > 0 && used > 0) attempts[episode] = used.coerceAtMost(limit)
        }
    }
}
