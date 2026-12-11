package app.aokuvue.android

import java.text.Normalizer
import java.util.Locale

/** Rank candidates without automatically confirming a title or a season. */
object ProviderTitleMatcher {
    private fun normalize(value: String): String = Normalizer.normalize(value.take(500), Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    private val seasons = listOf(Regex("\\bseason\\s*(\\d{1,2})\\b"), Regex("\\b(\\d{1,2})(?:st|nd|rd|th) season\\b"))
    private val parts = listOf(Regex("\\bpart\\s*(\\d{1,2})\\b"))
    private fun numbers(value: String, patterns: List<Regex>): Set<Int> =
        patterns.flatMap { it.findAll(value).mapNotNull { m -> m.groupValues[1].toIntOrNull() }.toList() }.toSet()
    private fun mismatch(a: Set<Int>, b: Set<Int>) = a.isNotEmpty() && b.isNotEmpty() && a.intersect(b).isEmpty()
    fun score(expected: String, actual: String): Double {
        val a = normalize(expected)
        val b = normalize(actual)
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        val x = a.split(" ").toSet()
        val y = b.split(" ").toSet()
        val overlap = x.intersect(y).size.toDouble() / x.union(y).size
        val contained = if (a.contains(b) || b.contains(a)) .82 + .15 * minOf(a.length, b.length).toDouble() / maxOf(a.length, b.length) else 0.0
        return (maxOf(overlap, contained) -
            (if (mismatch(numbers(a, seasons), numbers(b, seasons))) .4 else 0.0) -
            (if (mismatch(numbers(a, parts), numbers(b, parts))) .22 else 0.0)).coerceAtLeast(0.0)
    }
    fun rank(expected: List<String>, items: List<AnikotoSource.Series>): List<AnikotoSource.Series> =
        items.distinctBy { it.url }.sortedWith(compareByDescending<AnikotoSource.Series> {
            candidate -> expected.maxOfOrNull { score(it, candidate.title) } ?: 0.0
        }.thenBy { it.title.lowercase(Locale.ROOT) }.thenBy { it.url })
}
