package app.aokuvue.android

import java.util.Locale

object LibraryPresentation {
    fun select(entries: List<Library.Entry>, filter: String, sort: String): List<Library.Entry> {
        val filtered = entries.filter {
            when (filter) {
                "ANIME", "MANGA" -> it.media.type == filter
                "DONE" -> it.media.count > 0 && it.progress >= it.media.count
                else -> true
            }
        }
        val byTitle = compareBy<Library.Entry> { it.media.title.lowercase(Locale.ROOT) }.thenBy { it.media.id }
        return if (sort == "PROGRESS") filtered.sortedWith(compareByDescending<Library.Entry> {
            if (it.media.count > 0) it.progress.toDouble() / it.media.count else -1.0
        }.then(byTitle)) else filtered.sortedWith(byTitle)
    }
}
