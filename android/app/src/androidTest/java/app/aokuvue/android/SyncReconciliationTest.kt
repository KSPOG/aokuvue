package app.aokuvue.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncReconciliationTest {
    @Test fun automaticProgressRespectsPendingCorrection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val queue = SyncQueue(context)
        val account = 987654328
        val media = 987654329
        try {
            queue.clear(account)
            queue.enqueueManual(account, media, 8)
            queue.enqueue(account, media, 7)
            assertTrue(queue.entries(account).isEmpty())
            queue.enqueue(account, media, 9)
            assertEquals(9, queue.entries(account).single().progress)
            assertEquals(8, queue.manualEntries(account).single().progress)
        } finally {
            queue.clear(account)
        }
    }

    @Test fun pendingCountIsScopedAndTracksReplacementAndDeletion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val queue = SyncQueue(context)
        val account = 987654325
        val other = 987654326
        val media = 987654327
        try {
            queue.clear(account)
            queue.clear(other)
            queue.enqueue(account, media, 4)
            queue.enqueue(account, media, 7)
            queue.enqueue(other, media, 2)
            assertEquals(1, queue.pendingCount(account))
            queue.enqueueManual(account, media, 0)
            queue.enqueueStatus(account, media, ListStatus.PAUSED)
            assertEquals(2, queue.pendingCount(account))
            queue.enqueueDeletion(account, media)
            assertEquals(1, queue.pendingCount(account))
            queue.acknowledgeDeletion(account, queue.deletions(account).single())
            assertEquals(0, queue.pendingCount(account))
            assertEquals(1, queue.pendingCount(other))
        } finally {
            queue.clear(account)
            queue.clear(other)
        }
    }

    @Test fun queuedProgressAndExplicitCorrectionsSurviveRemoteRefresh() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val account = 987654321
        val id = 987654322
        val media = MediaTitle(id, "Reconciliation fixture", "ANIME", "", "", "", "", 24, 0)
        val library = Library(context)
        val queue = SyncQueue(context)
        try {
            queue.clear(account)
            library.remove(id)
            queue.enqueue(account, id, 9)
            val remote = listOf(AniListAccount.RemoteEntry(media, 3, "CURRENT"))
            fun merge() {
                val snapshot = queue.snapshot(account)
                library.mergeRemote(remote, snapshot.statuses, snapshot.exactProgress, snapshot.hiddenIds, snapshot.automaticProgress)
            }
            merge()
            assertEquals(9, library.get(id)?.progress)
            queue.enqueueManual(account, id, 0)
            queue.enqueueStatus(account, id, ListStatus.PAUSED)
            merge()
            assertEquals(0, library.get(id)?.progress)
            assertEquals(ListStatus.PAUSED, library.get(id)?.status)
            queue.enqueueDeletion(account, id)
            merge()
            assertNull(library.get(id))
            assertTrue(queue.snapshot(account).automaticProgress.isEmpty())
            assertTrue(queue.snapshot(account).exactProgress.isEmpty())
        } finally {
            queue.clear(account)
            library.remove(id)
        }
    }
}
