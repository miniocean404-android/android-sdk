package com.miniocean404.sdk.debugkit.okhttp

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.debugkit.core.network.NetworkRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.UUID

internal class PersistentNetworkStoreTest {
    @Test
    fun migratesVerifiedRedactedHistoryOnlyOnceAndPreservesUnknownPartition() =
        withPrivateFiles { context ->
            val old = File(context.filesDir, "network-records.json")
            val plaintext =
                """{"records":[{"id":1,"logicalRequestId":"a","method":"GET","url":"https://example.com/?token=legacy-secret",
                    "requestHeaders":[{"name":"Authorization","value":"legacy-secret"}],"responseHeaders":[],
                    "durationMillis":42,"startedAtMillis":100,"errorMessage":"legacy-secret"}]}"""
            old.writeText(plaintext)
            val first = PersistentNetworkStore(context)
            first.initialize()
            val record = first.records.value.single()
            assertEquals(42L, record.durationMillis)
            assertNull(record.partitionKey)
            assertFalse(old.exists())
            assertFalse(
                context.noBackupFilesDir
                    .walkTopDown()
                    .filter {
                        it.isFile
                    }.any { it.readBytes().toString(Charsets.UTF_8).contains("legacy-secret") },
            )
            assertFalse(Json.encodeToString(NetworkRecord.serializer(), record).contains("legacy-secret"))
            // Crash after destination commit, before unlink of the same legacy payload.
            old.writeText(plaintext)
            val restarted = PersistentNetworkStore(context)
            restarted.initialize()
            assertEquals(listOf(record), restarted.records.value)
            assertFalse(old.exists())
            restarted.clearPartition("current")
            assertEquals(listOf(record), restarted.records.value)
            old.writeText("unfinished legacy-secret")
            val failed = PersistentNetworkStore(context)
            val error = runCatching { failed.initialize() }.exceptionOrNull()
            assertTrue(error is IOException)
            assertFalse(error.toString().contains("legacy-secret"))
            assertTrue(error?.cause != null)
            assertTrue(old.exists())
            assertTrue(failed.legacyImportFailed)
            failed.isolateLegacyHistory()
            val recovered = PersistentNetworkStore(context)
            recovered.initialize()
            assertTrue(recovered.hasIsolatedHistory.value)
            assertEquals(listOf(record), recovered.records.value)
            assertFalse(old.exists())
            assertEquals("unfinished legacy-secret", File(context.noBackupFilesDir, "debug-kit/legacy-network-records.json").readText())
        }

    @Test
    fun concurrentCapturesRespectPersistedBudgetsAndCannotUndoClear() =
        withPrivateFiles { context ->
            val store = PersistentNetworkStore(context)
            store.initialize()
            assertEquals(1000, store.recordLimit.value)
            assertEquals(8192, store.bodyLimitBytes.value)
            store.setLimits(3, 8192, 65536)
            coroutineScope {
                repeat(16) { index -> launch(Dispatchers.Default) { store.append(record(index)) } }
            }
            assertTrue(store.bytes("even") > 0)
            assertEquals(listOf(15L, 14L, 13L), store.records.value.map { it.startedAtMillis })
            store.clearPartition("even")
            assertEquals(listOf(15L, 13L), store.records.value.map { it.startedAtMillis })
            store.setLimits(1000, 1024, 512)
            store.bytes("odd")
            assertTrue(store.records.value.size < 2)
            store.append(record(100))
            store.clear()
            assertEquals(0L, store.bytes("even"))
            val restarted = PersistentNetworkStore(context)
            restarted.initialize()
            assertTrue(restarted.records.value.isEmpty())
            assertEquals(512L, restarted.diskLimitBytes.value)
            assertEquals(1024, restarted.bodyLimitBytes.value)
            restarted.setPersistenceEnabled(false)
            restarted.append(record(101))
            assertEquals(0L, restarted.bytes("odd"))
            val disabled = PersistentNetworkStore(context)
            disabled.initialize()
            assertFalse(disabled.enabled.value)
            assertTrue(disabled.records.value.isEmpty())
        }

    @Test
    fun oversizeExchangePreservesRecentRecordsAcrossRestart() =
        withPrivateFiles { context ->
            val store = PersistentNetworkStore(context)
            store.initialize()
            store.setLimits(2, 8192, 4096)
            store.append(record(1))
            store.append(record(2))
            store.append(record(3).copy(responseBody = "a".repeat(8192)))
            store.bytes("odd")
            val expected = listOf(record(2), record(1))
            assertEquals(expected, store.records.value)
            val restarted = PersistentNetworkStore(context)
            restarted.initialize()
            assertEquals(expected, restarted.records.value)
        }

    @Test
    fun disablingHidesRecordsEvenIfArchiveClearNeedsRetry() =
        withPrivateFiles { context ->
            org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 31)
            val store = PersistentNetworkStore(context)
            store.initialize()
            store.append(record(1))
            assertTrue(store.bytes("odd") > 0)
            val file = File(context.noBackupFilesDir, "debug-kit/network-history.v1")
            // API 31+ AtomicFile stages writes in a sibling .new before renaming.
            val blocked = File(file.parentFile, file.name + ".new")
            assertTrue(blocked.mkdir())
            File(blocked, "block-write").writeText("test")
            store.setPersistenceEnabled(false)
            assertEquals(0L, store.bytes("odd"))
            assertFalse(store.enabled.value)
            assertTrue(store.records.value.isEmpty())
            assertTrue(store.diagnostic.value != null)
            assertTrue(blocked.deleteRecursively())
            store.setPersistenceEnabled(true)
            assertEquals(0L, store.bytes("odd"))
            val restarted = PersistentNetworkStore(context)
            restarted.initialize()
            assertTrue(restarted.enabled.value)
            assertTrue(restarted.records.value.isEmpty())
        }

    private fun record(index: Int) =
        NetworkRecord(
            id = index.toLong(),
            logicalRequestId = "r$index",
            method = "GET",
            url = "https://example.com/$index",
            requestHeaders = emptyList(),
            responseHeaders = emptyList(),
            requestBody = null,
            responseBody = null,
            requestBodyTruncated = false,
            responseBodyTruncated = false,
            statusCode = 200,
            durationMillis = 1,
            startedAtMillis = index.toLong(),
            redirectChain = emptyList(),
            retryCount = 0,
            attemptCount = 1,
            failureStage = null,
            errorMessage = null,
            partitionKey = if (index % 2 == 0) "even" else "odd",
        )

    private fun withPrivateFiles(block: suspend (Context) -> Unit) =
        runBlocking(Dispatchers.IO) {
            val target = InstrumentationRegistry.getInstrumentation().targetContext
            val root = File(target.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
            val context =
                object : ContextWrapper(target) {
                    override fun getApplicationContext(): Context = this

                    override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }

                    override fun getNoBackupFilesDir(): File = File(root, "private").apply { mkdirs() }
                }
            try {
                block(context)
            } finally {
                root.deleteRecursively()
            }
        }
}
