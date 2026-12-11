package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ProviderDirectoryFilterTest {
    @Test fun filtersPreserveOriginalRanksAndAccessClassification() {
        val entries = listOf(
            ProviderDirectory.Entry("anikoto", "Anikoto", false),
            ProviderDirectory.Entry("example", "Example", false),
            ProviderDirectory.Entry("netflix", "Netflix", false, true)
        )
        val rows = ProviderDirectory().rank(SourceKind.ANIME, entries)
        assertEquals(listOf(3), ProviderDirectory.filter(rows, "net", false, true).map { it.rank })
        assertEquals(listOf(1), ProviderDirectory.filter(rows, "", true, false).map { it.rank })
        assertTrue(ProviderDirectory.filter(rows, "", true, true).isEmpty())
    }

    @Test fun mergingRetainsAdditionalMetadataWithoutChangingOrder() {
        val top = listOf(ProviderDirectory.Entry("example", "Example", false))
        val low = listOf(ProviderDirectory.Entry("example", "Alternate", true, true),
            ProviderDirectory.Entry("other", "Other", false))
        val merged = ProviderDirectory.merge(top, low)
        assertEquals(listOf("example", "other"), merged.map { it.id })
        assertEquals("Example", merged.first().name)
        assertTrue(merged.first().licensed)
        assertTrue(merged.first().multiSource)
    }
}
