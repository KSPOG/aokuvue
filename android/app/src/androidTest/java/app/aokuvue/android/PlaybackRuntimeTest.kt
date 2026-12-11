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
    @Test fun decodesLocalVideoAndAdvancesPlayback() = playFixture("runtime-fixture.mp4")
    @Test fun playsLocalHls() = playFixture("hls/index.m3u8")
    @Test fun playsLocalDash() = playFixture("dash/index.mpd")

    @Test fun playsExtensionlessHls() = playFixture("hls/index.m3u8", "hls")
    @Test fun playsExtensionlessDash() = playFixture("dash/index.mpd", "dash")

    private fun playFixture(asset: String, format: String? = null) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = File(context.cacheDir, "playback-" + java.util.UUID.randomUUID()).apply { mkdirs() }
        val assets = instrumentation.context.assets
        fun copy(path: String) {
            val children = assets.list(path).orEmpty()
            if (children.isNotEmpty()) children.forEach { copy(path + "/" + it) }
            else {
                val destination = File(directory, path)
                destination.parentFile?.mkdirs()
                assets.open(path).use { input -> destination.outputStream().use { input.copyTo(it) } }
            }
        }
        copy(asset.substringBeforeLast('/', asset))
        val original = File(directory, asset)
        val fixture = if (format == null) original else File(original.parentFile, "manifest").also { check(original.renameTo(it)) }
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
                player.setMediaItem(MediaItem.Builder().setUri(Uri.fromFile(fixture)).apply {
                    StreamFormat.resolve(fixture.toURI().toString(), format)?.let { setMimeType(it) }
                }.build())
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
            directory.deleteRecursively()
        }
    }
}
