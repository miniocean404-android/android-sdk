package com.miniocean404.sdk.debugkit.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import com.miniocean404.sdk.debugkit.core.mock.MockRules
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class PreferenceRecoveryTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule val temporary = TemporaryFolder(target.cacheDir)

    private fun isolatedContext() =
        object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this

            override fun getNoBackupFilesDir(): File = temporary.root
        }

    @Test
    fun invalidMockRulesRetainTheDecodeCauseWithoutChangingPreferences() =
        runBlocking {
            val context = isolatedContext()
            val store = DebugPreferenceStore(context)
            val original = "private-invalid-rule"
            val digest = MessageDigest.getInstance("SHA-256").digest(original.toByteArray()).toHexString()
            val backupKey = "mock.rules.v1.quarantine.$digest"
            store.write("host.setting", "keep")
            store.write("mock.rules.v1", original)

            val error = expectIoFailure { MockRules(store).load() }

            assertTrue(error.cause is IllegalArgumentException)
            assertFalse(error.message.orEmpty().contains(original))
            assertEquals(original, store.read("mock.rules.v1"))

            val retry = MockRules(DebugPreferenceStore(context))
            expectIoFailure { retry.load() }
            assertEquals(original, store.read("mock.rules.v1"))
            assertNull(store.read(backupKey))
            val confirmed = requireNotNull(retry.corruption.value)
            store.write("mock.rules.v1", "[ ]")
            expectIoFailure { retry.isolateCorruptRules(confirmed) }
            assertEquals("[ ]", store.read("mock.rules.v1"))
            assertNull(store.read(backupKey))

            store.write("mock.rules.v1", original)
            expectIoFailure { retry.load() }
            retry.isolateCorruptRules(requireNotNull(retry.corruption.value))
            val freshStore = DebugPreferenceStore(context)
            val freshRules = MockRules(freshStore)
            freshRules.load()
            assertTrue(freshRules.rules.value.isEmpty())
            assertNull(freshRules.corruption.value)
            assertEquals("[]", freshStore.read("mock.rules.v1"))
            assertEquals(original, freshStore.read(backupKey))
            assertEquals("keep", freshStore.read("host.setting"))
        }

    private suspend fun expectIoFailure(action: suspend () -> Unit): IOException {
        try {
            action()
        } catch (error: IOException) {
            return error
        }
        throw AssertionError("Expected IOException")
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
