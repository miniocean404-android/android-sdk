package com.miniocean404.sdk.infrastructure.storage

import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

internal class HistoricalResourceTest {
    @Test
    fun reopensHistoricalCacheAndStopsWriterBeforeClearingOnlyOwnedFiles() = runBlocking(Dispatchers.IO) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val snapshot = EnvironmentSnapshot("retired", emptyMap(), UUID.randomUUID().toString())
        val original = PartitionStorage(context)
        val directory = original.cacheDirectory(snapshot, "images")
        val managed = File(directory, "sample")
        val shared = File.createTempFile("offline", ".txt", context.filesDir)
        try {
            managed.writeText("abc")
            val storage = PartitionStorage(context)
            val resource = storage.resources().single { it.partitionKey == snapshot.partitionKey }
            assertNull(storage.bytes(resource))
            assertFalse(storage.clear(resource))
            val writer = java.io.FileOutputStream(managed, true)
            storage.registerActive(resource) { writer.close() }
            var owns = false
            storage.registerHandler("cache", "images", object : ResourceHandler {
                override fun owns(resource: PartitionResource): Boolean =
                    owns && storage.cachePath(resource) == directory

                override suspend fun bytes(resource: PartitionResource): Long = managed.length()

                override suspend fun clear(resource: PartitionResource) {
                    check(runCatching { writer.write(1) }.isFailure) { "Writer still open" }
                    check(managed.delete())
                }
            })
            assertFalse(storage.clear(resource))
            owns = true
            assertEquals(3L, storage.bytes(resource))
            assertTrue(storage.clear(resource))
            assertFalse(managed.exists())
            assertTrue(shared.exists())
        } finally {
            directory.deleteRecursively()
            shared.delete()
        }
    }
}
