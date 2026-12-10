package app.aokuvue.android
import org.junit.Assert.*
import org.junit.Test

class AnikotoSourceTest {
    @Test fun searchRejectsForeignHost() {
        val html = """<a class="name d-title" href="/watch/one">One</a><a class="name d-title" href="https://example.org/watch/two">Two</a>"""
        assertEquals(listOf("One"), AnikotoSource.parseSearch(html).map { it.title })
    }
    @Test fun episodesRequireServerIdsAndSort() {
        val html = """<a data-id="2" data-num="2" data-ids="a"></a><a data-id="1" data-num="1" data-ids="b"></a><a data-id="3" data-num="3"></a>"""
        assertEquals(listOf(1, 2), AnikotoSource.parseEpisodes(html).map { it.number })
    }
    @Test fun serverLanguagesArePreserved() {
        val html = """<div class="type" data-type="sub"><li data-link-id="a">One</li></div><div class="type" data-type="dub"><li data-link-id="b">Two</li></div>"""
        assertEquals(listOf("sub", "dub"), AnikotoSource.parseServers(html).map { it.language })
    }
}
