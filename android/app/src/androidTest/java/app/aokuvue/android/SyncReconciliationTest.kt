package app.aokuvue.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncReconciliationTest {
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
