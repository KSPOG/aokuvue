package app.aokuvue.android

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AndroidUpdatesTest {
    private fun release(version: String, draft: Boolean = false, android: Boolean = true, validAsset: Boolean = true): JSONObject {
        val tag = if (android) "android-v" + version else "v" + version
        val name = "Aokuvue-Android-v" + version + ".apk"
        val url = "https://github.com/KSPOG/aokuvue/releases/download/" + tag + "/" + name
        return JSONObject().put("tag_name", tag).put("draft", draft).put("prerelease", true)
            .put("assets", JSONArray().put(JSONObject().put("name", name).put("state", "uploaded")
                .put("size", 100).put("browser_download_url", if (validAsset) url else "https://example.com/fake.apk")))
    }

    @Test fun comparesNumericVersions() {
        assertTrue(AndroidUpdates.newer("0.100.0", "0.28.0"))
        assertTrue(AndroidUpdates.newer("1.0.0", "0.99.99"))
        assertFalse(AndroidUpdates.newer("0.28.0", "0.28.0"))
        assertFalse(AndroidUpdates.newer("0.27.9", "0.28.0"))
        assertFalse(AndroidUpdates.newer("99999999999.0.0", "0.28.0"))
        assertFalse(AndroidUpdates.newer("0.29.0-beta", "0.28.0"))
    }

    @Test fun choosesHighestEligibleAndroidPrerelease() {
        val input = JSONArray().put(release("0.29.0")).put(release("0.31.0"))
            .put(release("0.30.0")).put(release("9.0.0", draft = true))
            .put(release("8.0.0", android = false)).put(release("7.0.0", validAsset = false))
        val selected = checkNotNull(AndroidUpdates.select(input, "0.28.0"))
        assertEquals("0.31.0", selected.version)
        assertEquals("https://github.com/KSPOG/aokuvue/releases/download/android-v0.31.0/Aokuvue-Android-v0.31.0.apk", selected.apk)
    }

    @Test fun noNewerEligibleAssetReturnsNull() {
        assertNull(AndroidUpdates.select(JSONArray().put(release("0.28.0")).put(release("0.27.0"))
            .put(release("0.29.0", validAsset = false)), "0.28.0"))
        assertNull(AndroidUpdates.select(JSONArray(), "0.28.0"))
    }
}
