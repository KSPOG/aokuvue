package app.aokuvue.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import android.net.Uri
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaybackRuntimeTest {
    @Test fun decodesLocalVideoAndAdvancesPlayback() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val fixture = File(context.cacheDir, "runtime-fixture.mp4")
        instrumentation.context.assets.open("runtime-fixture.mp4").use { input ->
            fixture.outputStream().use { input.copyTo(it) }
        }
        val ready = CountDownLatch(1)
        val ended = CountDownLatch(1)
        val failure = AtomicReference<PlaybackException?>()
        var instance: ExoPlayer? = null

        try {
            instrumentation.runOnMainSync {
                val player = ExoPlayer.Builder(context).build()
                instance = player
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) ready.countDown()
                        if (state == Player.STATE_ENDED) ended.countDown()
                    }
                    override fun onPlayerError(error: PlaybackException) {
                        failure.set(error)
                        ready.countDown()
                        ended.countDown()
                    }
                })
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(fixture)))
                player.prepare()
            }
            assertTrue("Player never became ready", ready.await(30, TimeUnit.SECONDS))
            assertNull(failure.get())
            instrumentation.runOnMainSync {
                val player = checkNotNull(instance)
                assertTrue("Fixture duration must be positive", player.duration > 0)
                assertTrue("Video track must be present", player.currentTracks.groups.any { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO })
                player.play()
            }
            assertTrue("Playback did not finish", ended.await(30, TimeUnit.SECONDS))
            assertNull(failure.get())
            instrumentation.runOnMainSync {
                val player = checkNotNull(instance)
                assertEquals(Player.STATE_ENDED, player.playbackState)
                assertTrue("Playback position did not advance", player.currentPosition >= 1000)
            }
        } finally {
            instrumentation.runOnMainSync { instance?.release() }
            fixture.delete()
        }
    }
}
