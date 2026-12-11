package app.aokuvue.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SourcePreferencesRuntimeTest {
    @Test fun explicitPreferenceAndFallbackConsentSurviveReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val id = Int.MAX_VALUE - 901
        val endpoint = "https://example.org/catalog"
        val storage = context.getSharedPreferences("source_preferences", android.content.Context.MODE_PRIVATE)
        val before = storage.all.toMap()
        try {
            val preferences = SourcePreferences(context)
            preferences.set(id, SourceKind.ANIME, endpoint, "episode_catalog")
            preferences.setCrossProviderFallback(id, true)
            val reopened = SourcePreferences(context)
            assertEquals("episode_catalog", reopened.preferred(id, SourceKind.ANIME, endpoint)?.id)
            assertNull(reopened.preferred(id, SourceKind.ANIME, null))
            assertTrue(reopened.crossProviderFallback(id))
            assertNull(reopened.preferred(id, SourceKind.MANGA, endpoint))
            reopened.set(id, SourceKind.ANIME, endpoint, null)
            assertNull(reopened.preferred(id, SourceKind.ANIME, endpoint))
            assertTrue(reopened.crossProviderFallback(id))
        } finally {
            val editor = storage.edit().clear()
            before.forEach { (key, value) ->
                when (value) {
                    is String -> editor.putString(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                }
            }
            editor.commit()
        }
    }
}
