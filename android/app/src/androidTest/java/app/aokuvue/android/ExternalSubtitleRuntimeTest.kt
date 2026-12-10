package app.aokuvue.android

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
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
class ExternalSubtitleRuntimeTest {
    @Test fun webVtt() = checkSubtitle("vtt", "WEBVTT\n\n00:00:00.000 --> 00:00:02.800\nAokuvue external cue\n", 1)
    @Test fun subRip() = checkSubtitle("srt", "1\n00:00:00,000 --> 00:00:02,800\nAokuvue external cue\n", 2)
    @Test fun ttml() = checkSubtitle("ttml", """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="00:00:00.000" end="00:00:02.800">Aokuvue external cue</p></div></body></tt>""", 3)

    private fun find(view: View, predicate: (View) -> Boolean): View? {
        if (predicate(view)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) {
            find(view.getChildAt(i), predicate)?.let { return it }
        }
        return null
    }

    private fun checkSubtitle(extension: String, contents: String, offset: Int) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = File(context.cacheDir, "player-runtime/external-" + extension).apply { mkdirs() }
        val video = File(directory, "video.mp4")
        instrumentation.context.assets.open("runtime-fixture.mp4").use { input ->
            video.outputStream().use { input.copyTo(it) }
        }
        val subtitle = File(directory, "subtitle." + extension).apply { writeText(contents) }
        val id = Int.MAX_VALUE - 260 - offset
        val media = MediaTitle(id, "External subtitle fixture", "ANIME", "", "", "", "", 1, 0)
        val prefs = MediaPreferences(context)
        prefs.set(id, false, "ja", 0)
        prefs.setSubtitles(id, false, "ja")
        prefs.remember(id, 1, Uri.fromFile(video).toString(), 0L)
        val intent = Intent(context, PlayerActivity::class.java)
            .putExtra("media", media.json().toString()).putExtra("episode", 1)
            .putStringArrayListExtra("urls", arrayListOf(Uri.fromFile(video).toString()))
        try {
            ActivityScenario.launch<PlayerActivity>(intent).use { scenario ->
                fun player(activity: PlayerActivity): Player =
                    checkNotNull((find(activity.window.decorView) { it is PlayerView } as? PlayerView)?.player)
                fun await(message: String, condition: (Player) -> Boolean) {
                    val deadline = android.os.SystemClock.elapsedRealtime() + 30000
                    while (android.os.SystemClock.elapsedRealtime() < deadline) {
                        var passed = false
                        scenario.onActivity { passed = condition(player(it)) }
                        if (passed) return
                        Thread.sleep(50)
                    }
                    fail(message)
                }
                await("Initial video not ready") { it.playbackState == Player.STATE_READY }
                scenario.onActivity { activity ->
                    val button = find(activity.window.decorView) { it is Button && it.text.toString() == "Add subtitle" }
                    checkNotNull(button).performClick()
                }
                // Wait for the actual dialog input, then set its entire value atomically.
                // Shell typing can race with IME focus and silently lose characters on CI.
                val automation = instrumentation.uiAutomation
                val expected = Uri.fromFile(subtitle).toString()
                val deadline = android.os.SystemClock.elapsedRealtime() + 10000
                var entered = false
                while (android.os.SystemClock.elapsedRealtime() < deadline) {
                    val root = automation.rootInActiveWindow
                    val field = root?.findAccessibilityNodeInfosByText("HTTPS .vtt, .srt or .ttml URL")
                        ?.firstOrNull { it.isEditable }
                    if (field != null) {
                        val args = android.os.Bundle().apply {
                            putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
                        }
                        field.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    }
                    instrumentation.waitForIdleSync()
                    val confirmed = automation.rootInActiveWindow?.findAccessibilityNodeInfosByText(expected)
                        ?.any { it.isEditable && it.text?.toString() == expected } == true
                    if (confirmed) { entered = true; break }
                    Thread.sleep(100)
                }
                assertTrue("Subtitle URL not entered exactly", entered)
                val root = checkNotNull(automation.rootInActiveWindow)
                val attach = root.findAccessibilityNodeInfosByText("Attach").firstOrNull {
                    it.isClickable && it.text?.toString()?.equals("Attach", true) == true
                }
                assertNotNull("Attach button not found", attach)
                assertTrue(checkNotNull(attach).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
                await("Subtitle attachment not applied") {
                    it.currentMediaItem?.localConfiguration?.subtitleConfigurations?.any { config -> config.uri == Uri.fromFile(subtitle) } == true
                }
                scenario.onActivity { player(it).play() }
                await("External subtitle cue not emitted: " + extension) {
                    it.currentCues.cues.any { cue -> cue.text?.toString()?.contains("Aokuvue external cue") == true }
                }
                assertTrue(prefs.subtitles(id))
                assertNull(prefs.subtitleLanguage(id))
            }
        } finally {
            Library(context).remove(id)
            directory.deleteRecursively()
        }
    }
}
