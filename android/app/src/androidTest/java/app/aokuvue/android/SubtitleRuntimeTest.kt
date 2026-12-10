package app.aokuvue.android

import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.media3.common.C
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
class SubtitleRuntimeTest {
    private fun findPlayer(view: View): PlayerView? {
        if (view is PlayerView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) {
            findPlayer(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    @Test fun embeddedSubtitleAndAutomaticEpisodeTransition() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = File(context.cacheDir, "player-runtime/subtitle-test").apply { mkdirs() }
        val first = File(directory, "first.mp4")
        val second = File(directory, "second.mp4")
        instrumentation.context.assets.open("runtime-subtitled.mp4").use { input ->
            first.outputStream().use { input.copyTo(it) }
        }
        instrumentation.context.assets.open("runtime-fixture.mp4").use { input ->
            second.outputStream().use { input.copyTo(it) }
        }
        val id = Int.MAX_VALUE - 251
        val media = MediaTitle(id, "Subtitle runtime fixture", "ANIME", "", "", "", "", 2, 0)
        val prefs = MediaPreferences(context)
        prefs.set(id, true, "ja", 0)
        prefs.setSubtitles(id, true, "eng")
        prefs.remember(id, 1, Uri.fromFile(first).toString(), 0L)
        prefs.remember(id, 2, Uri.fromFile(second).toString(), 0L)
        val intent = Intent(context, PlayerActivity::class.java)
            .putExtra("media", media.json().toString()).putExtra("episode", 1)
            .putStringArrayListExtra("urls", arrayListOf(Uri.fromFile(first).toString(), Uri.fromFile(second).toString()))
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
                        Thread.sleep(50)
                    }
                    fail(description)
                }
                await("Embedded text track and subtitle cue not observed") {
                    it.currentMediaItemIndex == 0 &&
                        it.currentTracks.groups.any { group -> group.type == C.TRACK_TYPE_TEXT && group.isSelected } &&
                        it.currentCues.cues.any { cue -> cue.text?.toString()?.contains("Aokuvue runtime subtitle") == true }
                }
                await("Automatic episode transition did not occur") { it.currentMediaItemIndex == 1 }
                assertEquals(1, Library(context).get(id)?.progress)
                await("Second episode did not finish") { it.playbackState == Player.STATE_ENDED }
                assertEquals(2, Library(context).get(id)?.progress)
            }
        } finally {
            Library(context).remove(id)
            directory.deleteRecursively()
        }
    }
}
