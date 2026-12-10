package app.aokuvue.android

import org.junit.Assert.*
import org.junit.Test

class ManualProgressTest {
    @Test fun explicitCorrectionOverridesHigherRemoteProgress() {
        assertEquals(2, ProgressMerge.reconcile(12, 15, 2))
        assertEquals(0, ProgressMerge.reconcile(12, 15, 0))
    }
    @Test fun ordinaryRefreshPreservesHigherProgress() {
        assertEquals(15, ProgressMerge.reconcile(12, 15, null))
        assertEquals(12, ProgressMerge.reconcile(12, 2, null))
    }
}
