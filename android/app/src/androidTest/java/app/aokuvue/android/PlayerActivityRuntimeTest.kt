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

    private fun findButton(view: View, label: String): android.widget.Button? {
        if (view is android.widget.Button && view.text.toString() == label) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) {
            findButton(view.getChildAt(i), label)?.let { return it }
        }
        return null
    }

    @Test fun pictureInPictureEntersAndRetainsPlayer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertTrue("CI emulator must support PiP",
            context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE))
        val directory = File(context.cacheDir, "player-runtime/pip").apply { mkdirs() }
        val video = File(directory, "fixture.mp4")
        instrumentation.context.assets.open("runtime-fixture.mp4").use { input ->
            video.outputStream().use { input.copyTo(it) }
        }
        val id = Int.MAX_VALUE - 281
        val media = MediaTitle(id, "PiP fixture", "ANIME", "", "", "", "", 1, 0)
        val prefs = MediaPreferences(context)
        prefs.set(id, false, "ja", 0)
        prefs.remember(id, 1, Uri.fromFile(video).toString(), 0L)
        val intent = Intent(context, PlayerActivity::class.java)
            .putExtra("media", media.json().toString()).putExtra("episode", 1)
            .putStringArrayListExtra("urls", arrayListOf(Uri.fromFile(video).toString()))
        try {
            ActivityScenario.launch<PlayerActivity>(intent).use { scenario ->
                lateinit var activity: PlayerActivity
                lateinit var original: Player
                scenario.onActivity { activity = it }
                fun await(message: String, condition: () -> Boolean) {
                    val deadline = android.os.SystemClock.elapsedRealtime() + 20000
                    while (android.os.SystemClock.elapsedRealtime() < deadline) {
                        var passed = false
                        instrumentation.runOnMainSync { passed = condition() }
                        if (passed) return
                        Thread.sleep(100)
                    }
                    fail(message)
                }
                await("Initial PiP video not ready") {
                    findPlayer(activity.window.decorView)?.player?.playbackState == Player.STATE_READY
                }
                instrumentation.runOnMainSync {
                    original = checkNotNull(findPlayer(activity.window.decorView)?.player)
                    assertTrue(checkNotNull(findButton(activity.window.decorView, "PiP")).performClick())
                }
                await("System did not enter PiP or hide player controls") {
                    val view = findPlayer(activity.window.decorView)
                    activity.isInPictureInPictureMode && view?.player === original && !view.useController
                }
                instrumentation.runOnMainSync {
                    assertFalse(original.playWhenReady)
                    assertEquals(Player.STATE_READY, original.playbackState)
                    assertFalse(checkNotNull(findButton(activity.window.decorView, "PiP")).isShown)
                    activity.finish()
                }
            }
        } finally {
            Library(context).remove(id)
            directory.deleteRecursively()
        }
    }

    @Test fun fullscreenSurvivesRecreationAndBackExits() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = File(context.cacheDir, "player-runtime/fullscreen").apply { mkdirs() }
        val video = File(directory, "fixture.mp4")
        instrumentation.context.assets.open("runtime-fixture.mp4").use { input ->
            video.outputStream().use { input.copyTo(it) }
        }
        val id = Int.MAX_VALUE - 280
        val media = MediaTitle(id, "Fullscreen fixture", "ANIME", "", "", "", "", 1, 0)
        val prefs = MediaPreferences(context)
        prefs.set(id, false, "ja", 0)
        prefs.remember(id, 1, Uri.fromFile(video).toString(), 0L)
        val intent = Intent(context, PlayerActivity::class.java)
            .putExtra("media", media.json().toString()).putExtra("episode", 1)
            .putStringArrayListExtra("urls", arrayListOf(Uri.fromFile(video).toString()))
        try {
            ActivityScenario.launch<PlayerActivity>(intent).use { scenario ->
                scenario.onActivity { activity ->
                    assertTrue(checkNotNull(findButton(activity.window.decorView, "Fullscreen")).performClick())
                    assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, activity.requestedOrientation)
                    assertNotNull(findButton(activity.window.decorView, "Exit fullscreen"))
                }
                scenario.recreate()
                scenario.onActivity { activity ->
                    assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, activity.requestedOrientation)
                    assertNotNull(findButton(activity.window.decorView, "Exit fullscreen"))
                    activity.onBackPressed()
                    assertFalse(activity.isFinishing)
                    assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)
                    assertNotNull(findButton(activity.window.decorView, "Fullscreen"))
                }
                scenario.onActivity { activity ->
                    assertNotNull(findPlayer(activity.window.decorView)?.player)
                }
            }
        } finally {
            Library(context).remove(id)
            directory.deleteRecursively()
        }
    }

    @Test fun disabledAutoNextPausesAndAllowsManualAdvance() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = File(context.cacheDir, "player-runtime/pause-next").apply { mkdirs() }
        val first = File(directory, "first.mp4")
        val second = File(directory, "second.mp4")
        instrumentation.context.assets.open("runtime-fixture.mp4").use { input -> first.outputStream().use { input.copyTo(it) } }
        first.copyTo(second, overwrite = true)
        val id = Int.MAX_VALUE - 282
        val media = MediaTitle(id, "Pause next fixture", "ANIME", "", "", "", "", 2, 0)
        val preferences = context.getSharedPreferences("media_settings", android.content.Context.MODE_PRIVATE)
        val old = preferences.all["auto_next_episode"] as? Boolean
        val oldMark = preferences.all["auto_mark_watched"] as? Boolean
        preferences.edit().putBoolean("auto_next_episode", false).putBoolean("auto_mark_watched", true).commit()
        val settings = MediaPreferences(context)
        settings.set(id, true, "ja", 0)
        val intent = Intent(context, PlayerActivity::class.java)
            .putExtra("media", media.json().toString()).putExtra("episode", 1)
            .putStringArrayListExtra("urls", arrayListOf(Uri.fromFile(first).toString(), Uri.fromFile(second).toString()))
        try {
            ActivityScenario.launch<PlayerActivity>(intent).use { scenario ->
                fun await(message: String, condition: (Player) -> Boolean) {
                    val deadline = android.os.SystemClock.elapsedRealtime() + 30000
                    while (android.os.SystemClock.elapsedRealtime() < deadline) {
                        var passed = false
                        scenario.onActivity { activity ->
                            passed = findPlayer(activity.window.decorView)?.player?.let(condition) == true
                        }
                        if (passed) return
                        Thread.sleep(100)
                    }
                    fail(message)
                }
                await("Episode one did not pause after completion") { !it.playWhenReady && Library(context).get(id)?.progress == 1 }
                scenario.onActivity { activity ->
                    val player = checkNotNull(findPlayer(activity.window.decorView)?.player)
                    assertEquals(0, player.currentMediaItemIndex)
                    player.seekTo(1, 0L)
                    player.play()
                }
                await("Second episode did not play") { it.currentMediaItemIndex == 1 && it.playbackState == Player.STATE_ENDED }
                assertEquals(2, Library(context).get(id)?.progress)
            }
        } finally {
            preferences.edit().apply {
                if (old == null) remove("auto_next_episode") else putBoolean("auto_next_episode", old)
                if (oldMark == null) remove("auto_mark_watched") else putBoolean("auto_mark_watched", oldMark)
            }.commit()
            Library(context).remove(id)
            directory.deleteRecursively()
        }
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
                scenario.onActivity { activity ->
                    val report = activity.diagnostics()
                    assertEquals("Ready / paused", report.state)
                    assertTrue(report.positionMs >= 900L)
                    assertTrue(report.width > 0 && report.height > 0)
                    assertNotNull(report.errorCode)
                    assertFalse(report.summary().contains(valid.absolutePath))
                    assertNotNull(findButton(activity.window.decorView, "Options"))
                }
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
