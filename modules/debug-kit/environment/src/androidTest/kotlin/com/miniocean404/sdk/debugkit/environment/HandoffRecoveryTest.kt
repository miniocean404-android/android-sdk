package com.miniocean404.sdk.debugkit.environment

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.debugkit.core.DebugHandoffStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.UUID

class HandoffRecoveryTest {
    @Test
    fun onlyExplicitRecoveryCanRestoreTheVerifiedCheckpoint(): Unit =
        runBlocking {
            val target = InstrumentationRegistry.getInstrumentation().targetContext
            val root = File(target.cacheDir, "handoff-test-${UUID.randomUUID()}")
            check(root.mkdir())
            val isolated =
                object : ContextWrapper(target) {
                    override fun getApplicationContext(): Context = this

                    override fun getNoBackupFilesDir(): File = root
                }
            val directory = File(root, "debug-kit")
            val store = DebugHandoffStore(isolated)
            try {
                store.update { "committed-old" }
                store.checkpoint()
                store.update { "pending-new" }
                assertEquals("pending-new", store.read())
                assertEquals("committed-old", store.recoveryRecord())
                assertThrows(IllegalStateException::class.java) {
                    runBlocking { store.restore("committed-old") { it == "pending-new" } }
                }
                damagePayload(File(directory, "handoff"))
                assertThrows(IOException::class.java) { runBlocking { store.read() } }
                val saved = store.recoveryRecord()
                store.restore(saved) { it == "pending-new" }
                assertEquals("committed-old", DebugHandoffStore(isolated).read())
                damagePayload(File(directory, "recovery/handoff"))
                assertThrows(IllegalStateException::class.java) { runBlocking { store.recoveryRecord() } }
            } finally {
                check(root.deleteRecursively())
            }
        }

    private fun damagePayload(file: File) {
        RandomAccessFile(file, "rw").use {
            it.seek(4)
            val first = it.readUnsignedByte()
            it.seek(4)
            it.writeByte(first xor 1)
            it.fd.sync()
        }
    }
}
