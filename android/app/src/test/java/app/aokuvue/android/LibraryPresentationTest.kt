package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class LibraryPresentationTest {
    private fun entry(id: Int, title: String, type: String, count: Int, progress: Int) =
        Library.Entry(MediaTitle(id, title, type, "", "", "", "", count, 0), progress)
    private val entries = listOf(entry(1,"Zeta","ANIME",12,12), entry(2,"alpha","MANGA",20,5),
        entry(3,"Beta","ANIME",0,30))
    @Test fun filtersByMediaTypeAndKnownCompletion() {
        assertEquals(listOf(3,1), LibraryPresentation.select(entries,"ANIME","TITLE").map { it.media.id })
        assertEquals(listOf(2), LibraryPresentation.select(entries,"MANGA","TITLE").map { it.media.id })
        assertEquals(listOf(1), LibraryPresentation.select(entries,"DONE","TITLE").map { it.media.id })
    }
    @Test fun sortsByTitleOrKnownProgressRatio() {
        assertEquals(listOf(2,3,1), LibraryPresentation.select(entries,"ALL","TITLE").map { it.media.id })
        assertEquals(listOf(1,2,3), LibraryPresentation.select(entries,"ALL","PROGRESS").map { it.media.id })
    }
}
