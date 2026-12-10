package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class RecoveryBudgetTest {
    @Test fun boundedIndependentlyPerEpisode() {
        val budget = RecoveryBudget()
        repeat(3) { assertTrue(budget.claim(1)) }
        assertFalse(budget.claim(1))
        assertTrue(budget.claim(2))
        budget.reset(1)
        assertTrue(budget.claim(1))
    }

    @Test fun interruptedRequestRefundsOnlyOneAttempt() {
        val budget = RecoveryBudget(2)
        assertTrue(budget.claim(4))
        assertTrue(budget.claim(4))
        budget.refund(4)
        assertTrue(budget.claim(4))
        assertFalse(budget.claim(4))
        budget.refund(9)
        assertEquals(mapOf(4 to 2), budget.snapshot())
    }

    @Test fun restorePreservesLimitsAndRejectsInvalidEntries() {
        val budget = RecoveryBudget()
        budget.restore(mapOf(1 to 12, 2 to 1, 0 to 1, 3 to -1))
        assertEquals(mapOf(1 to 3, 2 to 1), budget.snapshot())
        assertFalse(budget.claim(1))
        assertTrue(budget.claim(2))
    }
}
