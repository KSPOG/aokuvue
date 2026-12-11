package app.aokuvue.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaPreferencesRuntimeTest {
    @Test fun inheritedDefaultsAndExplicitOverridesSurviveReopenAndReset() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storage = context.getSharedPreferences("media_settings", android.content.Context.MODE_PRIVATE)
        val before = storage.all.toMap()
        val id = 987654321
        try {
            val prefs = MediaPreferences(context)
            prefs.resetSeries(id)
            prefs.setDefaults(false, "en", 2160)
            prefs.setAdvancedDefaults(true, true, 1.5f, true, "ja")
            assertFalse(prefs.hasOverrides(id))
            assertFalse(prefs.autoplay(id))
            assertEquals("en", prefs.language(id))
            assertEquals(2160, prefs.height(id))
            assertTrue(prefs.autoSkipIntro(id))
            assertTrue(prefs.autoSkipOutro(id))
            assertEquals(1.5f, prefs.speed(id), 0f)
            assertEquals("ja", prefs.subtitleLanguage(id))
            prefs.set(id, true, "ja", 360)
            prefs.setAutoSkip(id, false, false)
            prefs.setSpeed(id, 0.75f)
            prefs.setSubtitles(id, false, null)
            val reopened = MediaPreferences(context)
            assertTrue(reopened.hasOverrides(id))
            assertTrue(reopened.autoplay(id))
            assertEquals(360, reopened.height(id))
            assertFalse(reopened.autoSkipIntro(id))
            assertFalse(reopened.autoSkipOutro(id))
            assertEquals(0.75f, reopened.speed(id), 0f)
            assertFalse(reopened.subtitles(id))
            assertNull(reopened.subtitleLanguage(id))
            reopened.resetSeries(id)
            assertFalse(reopened.hasOverrides(id))
            assertEquals(2160, reopened.height(id))
            assertEquals(1.5f, reopened.speed(id), 0f)
            assertTrue(reopened.subtitles(id))
            assertEquals("ja", reopened.subtitleLanguage(id))
        } finally {
            val editor = storage.edit().clear()
            before.forEach { (key, value) ->
                when (value) {
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is String -> editor.putString(key, value)
                }
            }
            editor.commit()
        }
    }
}
