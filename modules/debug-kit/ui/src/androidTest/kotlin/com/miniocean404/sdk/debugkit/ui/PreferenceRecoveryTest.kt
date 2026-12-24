package com.miniocean404.sdk.debugkit.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PreferenceRecoveryTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule val temporary = TemporaryFolder(target.cacheDir)

    private fun isolatedContext() =
        object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this

            override fun getNoBackupFilesDir(): File = temporary.root
        }

    @Test
    fun invalidBoolSurvivesRetryUntilOnlyItsKeyIsExplicitlyReset() =
        runBlocking {
            val context = isolatedContext()
            val store = DebugPreferenceStore(context)
            store.write("host.setting", "keep")
            store.write("ui.systemWindow", "private-invalid-input")
            val access = UiPreferenceAccess().apply { initialize(context) }
            var mode: Boolean? = null
            access.load("systemWindow", "false", String::toBooleanStrict) { mode = it }
            access.recover(reset = false)
            assertTrue(access.problem.orEmpty().contains("IllegalArgumentException"))
            assertFalse(access.problem.orEmpty().contains("private-invalid-input"))
            assertTrue(access.canReset)
            assertNull(mode)
            assertEquals("private-invalid-input", store.read("ui.systemWindow"))
            access.recover(reset = true)
            assertNull(access.problem)
            assertEquals(false, mode)
            assertEquals("false", store.read("ui.systemWindow"))
            assertEquals("keep", store.read("host.setting"))
        }

    @Test
    fun incompleteMmkvIsKeptIntactUntilStorageIsRepaired() =
        runBlocking {
            val context = isolatedContext()
            val store = DebugPreferenceStore(context)
            store.write("host.setting", "keep")
            store.write("ui.systemWindow", "true")
            val crc = File(temporary.root, "debug-kit/preferences.crc")
            val held = File(temporary.root, "test-backup")
            check(crc.renameTo(held))
            val access = UiPreferenceAccess().apply { initialize(context) }
            var mode: Boolean? = null
            access.load("systemWindow", "false", String::toBooleanStrict) { mode = it }
            assertTrue(access.problem.orEmpty().contains("IOException"))
            assertFalse(access.canReset)
            access.recover(reset = false)
            assertNull(mode)
            assertFalse(crc.exists())
            check(held.renameTo(crc))
            access.recover(reset = false)
            assertNull(access.problem)
            assertEquals(true, mode)
            assertEquals("keep", store.read("host.setting"))
        }
}
