package app.aokuvue.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountSessionRuntimeTest {
    @Test fun replacementInvalidatesOldSessionAndPreservesSameAccountOptions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = AccountToken(context)
        // This runs only in the isolated CI emulator; never overwrite a connected account.
        assertEquals(0, vault.userId())
        try {
            vault.save("synthetic-test-token", 987654321)
            vault.setAutoSync(true)
            vault.setAutoImport(true)
            val old = checkNotNull(vault.session())
            vault.save("synthetic-test-token", old.account)
            assertFalse(vault.isCurrent(old))
            assertTrue(vault.autoSync())
            assertTrue(vault.autoImport())
            assertTrue(vault.isCurrent(checkNotNull(vault.session())))
            assertTrue(runCatching { vault.whileCurrent(old) { error("stale action executed") } }.exceptionOrNull()?.message == "Account session changed")
            vault.clear()
            assertNull(vault.session())
        } finally {
            vault.clear()
        }
    }
}
