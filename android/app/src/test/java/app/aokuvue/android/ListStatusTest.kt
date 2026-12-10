package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ListStatusTest {
    @Test fun recognizesAllSupportedStatuses() {
        assertEquals(6, ListStatus.values().size)
        ListStatus.values().forEach { assertEquals(it, ListStatus.parse(it.name)) }
    }
    @Test fun unknownAndMissingValuesRemainUnset() {
        assertNull(ListStatus.parse(null))
        assertNull(ListStatus.parse(""))
        assertNull(ListStatus.parse("UNKNOWN"))
    }
}
