package com.miniocean404.sdk.debugkit.environment

import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.debugkit.core.DebugConfigVersions
import com.miniocean404.sdk.debugkit.core.DebugHandoffStore
import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class EnvironmentPersistenceTest {
    @Test
    fun aStagedVersionCannotReplaceAPreviouslySavedConfigOrItsCommittedPointer() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val old = DebugEnvironmentConfig("alpha", 1)
            val candidate = old.copy(environmentId = "beta", serial = SerialSelection(SerialSource.CUSTOM, "test"))
            val version = System.currentTimeMillis()
            val store = EnvironmentConfigStore(context)
            store.save(version, old)
            DebugHandoffStore(context).update { version.toString() }
            store.save(version + 1, candidate)
            assertThrows(IOException::class.java) { runBlocking { store.save(version, candidate) } }
            DebugPreferenceStore(context).write("handoff", "panel")
            val committed = DebugHandoffStore(context).read()!!.toLong()
            assertEquals(old, EnvironmentConfigStore(context).read(committed))
            assertEquals(candidate, EnvironmentConfigStore(context).read(version + 1))
            assertEquals("panel", DebugPreferenceStore(context).read("handoff"))
        }

    @Test
    fun corruptCandidateFailsWithoutOpeningAnotherVersion() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val versions = DebugConfigVersions(context)
            val store = EnvironmentConfigStore(context)
            val corrupt = System.nanoTime().ushr(1) + 1
            versions.save(corrupt, """{"schema":1,"version":$corrupt,"config":{"serial":"private-value"}}""")
            val failure = assertThrows(IOException::class.java) { runBlocking { store.read(corrupt) } }
            assertFalse(failure.message.orEmpty().contains("private-value"))
            assertTrue(failure.cause is IllegalArgumentException)
        }
}
