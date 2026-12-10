package app.aokuvue.android

import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerActivityRuntimeTest {
    private fun findPlayer(view: View): PlayerView? {
        if (view is PlayerView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) {
            findPlayer(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    @Test fun fallbackPlaybackAndLifecycle() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = File(context.cacheDir, "player-runtime").apply { mkdirs() }
        val valid = File(directory, "fixture.mp4")
        val invalid = File(directory, "invalid.mp4").apply { writeText("not a video") }
        instrumentation.context.assets.open("runtime-fixture.mp4").use { input ->
            valid.outputStream().use { input.copyTo(it) }
        }
        val id = Int.MAX_VALUE - 250
        val media = MediaTitle(id, "Runtime fixture", "ANIME", "", "", "", "", 1, 0)
        val prefs = MediaPreferences(context)
        prefs.set(id, false, "ja", 0)
        prefs.remember(id, 1, Uri.fromFile(valid).toString(), 0L)
        val intent = Intent(context, PlayerActivity::class.java)
            .putExtra("media", media.json().toString()).putExtra("episode", 1)
            .putStringArrayListExtra("urls", arrayListOf(Uri.fromFile(invalid).toString()))
            .putStringArrayListExtra("fallbackUrls", arrayListOf(Uri.fromFile(valid).toString()))
        try {
            ActivityScenario.launch<PlayerActivity>(intent).use { scenario ->
                fun await(description: String, condition: (Player) -> Boolean) {
                    val deadline = android.os.SystemClock.elapsedRealtime() + 30000
                    while (android.os.SystemClock.elapsedRealtime() < deadline) {
                        var passed = false
                        scenario.onActivity { activity ->
                            val player = findPlayer(activity.window.decorView)?.player
                            passed = player != null && condition(player)
                        }
                        if (passed) return
                        Thread.sleep(100)
                    }
                    fail(description)
                }
                await("Fallback did not become ready") { it.playbackState == Player.STATE_READY && it.currentMediaItem?.localConfiguration?.uri == Uri.fromFile(valid) }
                scenario.onActivity { activity ->
                    val player = checkNotNull(findPlayer(activity.window.decorView)?.player)
                    player.seekTo(1000L)
                    player.pause()
                }
                await("Seek did not complete") { it.playbackState == Player.STATE_READY && it.currentPosition >= 900L }
                scenario.moveToState(Lifecycle.State.CREATED)
                scenario.moveToState(Lifecycle.State.RESUMED)
                await("Player did not restore paused position") { it.playbackState == Player.STATE_READY && !it.playWhenReady && it.currentPosition >= 900L }
                scenario.onActivity { activity -> checkNotNull(findPlayer(activity.window.decorView)?.player).play() }
                await("Playback did not complete") { it.playbackState == Player.STATE_ENDED }
                assertEquals(1, Library(context).get(id)?.progress)
            }
        } finally {
            Library(context).remove(id)
            directory.deleteRecursively()
        }
    }
}
