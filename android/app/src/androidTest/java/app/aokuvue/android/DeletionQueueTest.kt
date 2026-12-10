package app.aokuvue.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeletionQueueTest {
    @Test fun deletionSupersedesWritesAndRequiresExplicitRestore() {
        val queue = SyncQueue(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = Int.MAX_VALUE - 100
        val media = 123
        queue.clear(account)
        try {
            queue.enqueue(account, media, 12)
            queue.enqueueStatus(account, media, ListStatus.CURRENT)
            queue.enqueueManual(account, media, 8)
            queue.enqueueDeletion(account, media)
            assertTrue(queue.entries(account).isEmpty())
            assertTrue(queue.statuses(account).isEmpty())
            assertTrue(queue.manualEntries(account).isEmpty())
            assertTrue(queue.isDeleted(account, media))
            queue.enqueue(account, media, 13)
            assertTrue(queue.entries(account).isEmpty())
            assertTrue(runCatching { queue.restore(account, media) }.isFailure)
            val first = queue.deletions(account).single()
            queue.enqueueDeletion(account, media)
            queue.acknowledgeDeletion(account, first)
            assertEquals(1, queue.deletions(account).size)
            queue.acknowledgeDeletion(account, queue.deletions(account).single())
            assertTrue(queue.deletions(account).isEmpty())
            assertTrue(media in queue.hiddenIds(account))
            queue.restore(account, media)
            assertFalse(queue.isDeleted(account, media))
            assertFalse(media in queue.hiddenIds(account))
        } finally {
            queue.clear(account)
        }
    }
}
