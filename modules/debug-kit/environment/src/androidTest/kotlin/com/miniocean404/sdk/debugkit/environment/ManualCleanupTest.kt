package com.miniocean404.sdk.debugkit.environment

import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.storage.PartitionResource
import com.miniocean404.sdk.infrastructure.storage.PartitionStorage
import com.miniocean404.sdk.infrastructure.storage.ResourceHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.UUID

internal class ManualCleanupTest {
    @Test
    fun historicalSelectionPreservesUnselectedFilesAndRetriesOnlyTheFailedResource() =
        runBlocking(Dispatchers.IO) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val storage = PartitionStorage(context)
            val id = UUID.randomUUID().toString()
            val retired = EnvironmentSnapshot(id, emptyMap(), "retired")
            val current = EnvironmentSnapshot(id, emptyMap(), "current")
            val other = EnvironmentSnapshot("other-$id", emptyMap(), "other")
            val fixtures = listOf(retired to "first", retired to "busy", current to "first", other to "first")
            val files =
                fixtures.associate { (snapshot, logicalId) ->
                    val resource = storage.track(snapshot, "cache", logicalId)
                    resource to File(storage.cacheDirectory(snapshot, logicalId), "data").apply { writeText("abc") }
                }
            val missing = storage.track(retired, "cache", "unmanaged")
            val unselected = storage.track(retired, "database", "keep")
            val database = context.getDatabasePath(storage.databaseName(unselected))
            database.parentFile!!.mkdirs()
            database.writeText("keep")
            try {
                for (logicalId in listOf("first", "busy")) {
                    storage.registerHandler(
                        "cache",
                        logicalId,
                        object : ResourceHandler {
                            override fun owns(resource: PartitionResource): Boolean = resource in files

                            override suspend fun bytes(resource: PartitionResource): Long = files.getValue(resource).length()

                            override suspend fun clear(resource: PartitionResource) {
                                check(files.getValue(resource).delete())
                            }
                        },
                    )
                }
                val blocked = files.keys.single { it.logicalId == "busy" }
                var busy = true
                storage.registerActive(blocked) { if (busy) throw IOException("still writing") }
                val cleanup = ManualCleanup(context, storage)
                val selected = cleanup.inventory().filter { it.resource.environmentId == id && it.resource.category == "cache" }
                assertEquals(4, selected.size)
                assertEquals(9L, selected.sumOf { it.bytes ?: 0 })
                cleanup.execute(selected)
                val report = ManualCleanup(context, storage).report()
                assertEquals(2, report.count { it.status == CleanupStatus.CLEARED })
                assertEquals(missing, report.single { it.status == CleanupStatus.UNMANAGED }.resource)
                assertEquals(blocked, report.single { it.status == CleanupStatus.FAILED }.resource)
                assertTrue(files.getValue(blocked).exists())
                assertEquals("keep", database.readText())
                busy = false
                cleanup.execute(cleanup.inventory().filter { it.resource == blocked }, retry = true)
                assertEquals(3, cleanup.report().count { it.status == CleanupStatus.CLEARED })
                assertFalse(files.getValue(blocked).exists())
                assertTrue(files.getValue(files.keys.single { it.environmentId == other.environmentId }).exists())
                assertTrue(runCatching { storage.track(retired, "cache", "busy") }.isFailure)
            } finally {
                database.delete()
                files.values.forEach { it.parentFile!!.deleteRecursively() }
            }
        }

    @Test
    fun interruptedClearRemainsUnconfirmedWhenReadingReportAgain() =
        runBlocking(Dispatchers.IO) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val storage = PartitionStorage(context)
            val snapshot = EnvironmentSnapshot(UUID.randomUUID().toString(), emptyMap(), "retired")
            val resource = storage.track(snapshot, "cache", "cancel")
            val file = File(storage.cacheDirectory(snapshot, "cancel"), "data").apply { writeText("test") }
            try {
                storage.registerHandler(
                    "cache",
                    "cancel",
                    object : ResourceHandler {
                        override fun owns(resource: PartitionResource): Boolean = resource.partitionKey == snapshot.partitionKey

                        override suspend fun bytes(resource: PartitionResource): Long = file.length()

                        override suspend fun clear(resource: PartitionResource) {
                            check(file.delete())
                            throw CancellationException("interrupted")
                        }
                    },
                )
                val cleanup = ManualCleanup(context, storage)
                val failure = runCatching { cleanup.execute(cleanup.inventory().filter { it.resource == resource }) }.exceptionOrNull()
                assertTrue(failure is CancellationException)
                file.writeText("preserve")
                val restored = ManualCleanup(context, PartitionStorage(context)).report().single()
                assertEquals(resource, restored.resource)
                assertEquals(CleanupStatus.UNCONFIRMED, restored.status)
                assertEquals("preserve", file.readText())
            } finally {
                file.parentFile!!.deleteRecursively()
            }
        }
}
