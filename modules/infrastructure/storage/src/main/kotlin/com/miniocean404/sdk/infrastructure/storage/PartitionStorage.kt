package com.miniocean404.sdk.infrastructure.storage

import android.content.Context
import android.util.AtomicFile
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

public data class PartitionResource(
    public val environmentId: String,
    public val partitionKey: String,
    public val category: String,
    public val logicalId: String,
) {
    init {
        require(environmentId.isNotBlank() && partitionPattern.matches(partitionKey))
        require(identifier.matches(category) && identifier.matches(logicalId))
    }
}

private val partitionPattern = Regex("[0-9a-f]{64}")
private val identifier = Regex("[a-zA-Z][a-zA-Z0-9_-]{0,63}")

public interface ResourceHandler {
    public fun owns(resource: PartitionResource): Boolean

    public suspend fun bytes(resource: PartitionResource): Long

    public suspend fun clear(resource: PartitionResource)
}

/** Share one instance between factories, workers and cleanup in the business process.
 * Callbacks run under the storage lock and must not re-enter this registry.
 */
public class PartitionStorage(
    context: Context,
) {
    private val app = context.applicationContext
    private val index by lazy { AtomicFile(File(app.noBackupFilesDir, "partition-storage-index.json")) }
    private val handlers = ConcurrentHashMap<Pair<String, String>, ResourceHandler>()
    private val active = mutableMapOf<PartitionResource, MutableList<suspend () -> Unit>>()
    private val stopped = mutableSetOf<PartitionResource>()
    private val stoppedPartitions = mutableSetOf<String>()
    private val mutex = Mutex()

    public fun registerHandler(
        category: String,
        logicalId: String,
        handler: ResourceHandler,
    ) {
        require(identifier.matches(category) && identifier.matches(logicalId))
        check(handlers.putIfAbsent(category to logicalId, handler) == null) { "Resource handler already registered" }
    }

    public suspend fun track(
        snapshot: EnvironmentSnapshot,
        category: String,
        logicalId: String,
    ): PartitionResource =
        locked {
            val resource = PartitionResource(snapshot.environmentId, snapshot.partitionKey, category, logicalId)
            ensureWritable(resource)
            val rows = readIndex()
            if (rows.add(resource)) writeIndex(rows)
            resource
        }

    public suspend fun databaseName(
        snapshot: EnvironmentSnapshot,
        logicalId: String,
    ): String = databaseName(track(snapshot, "database", logicalId))

    public fun databaseName(resource: PartitionResource): String {
        require(resource.category == "database")
        return filename(resource) + ".db"
    }

    /** Returns the historical cache path without creating a directory. Call on an IO dispatcher. */
    public fun cachePath(resource: PartitionResource): File {
        val name =
            when (resource.category) {
                "cache" -> filename(resource)
                "http-cache" -> "http-" + filename(resource)
                else -> throw IllegalArgumentException("Resource is not a partition cache")
            }
        return File(app.cacheDir, name)
    }

    public suspend fun cacheDirectory(
        snapshot: EnvironmentSnapshot,
        logicalId: String,
    ): File = cacheDirectory(track(snapshot, "cache", logicalId))

    public suspend fun httpCacheDirectory(
        snapshot: EnvironmentSnapshot,
        logicalId: String,
    ): File = cacheDirectory(track(snapshot, "http-cache", logicalId))

    private suspend fun cacheDirectory(resource: PartitionResource): File =
        locked {
            ensureWritable(resource)
            val directory = cachePath(resource)
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create partition cache directory")
            directory
        }

    private fun filename(resource: PartitionResource): String {
        val id = MessageDigest.getInstance("SHA-256").digest(resource.logicalId.toByteArray()).toHexString()
        return "sdk-" + resource.partitionKey + "-" + id
    }

    public suspend fun resources(): Set<PartitionResource> = locked { readIndex() }

    public suspend fun registerActive(
        resource: PartitionResource,
        stopAndClose: suspend () -> Unit,
    ): Unit =
        locked {
            ensureWritable(resource)
            require(resource in readIndex()) { "Resource is absent from partition index" }
            active.getOrPut(resource) { mutableListOf() }.add(stopAndClose)
            Unit
        }

    public suspend fun bytes(resource: PartitionResource): Long? =
        locked {
            handler(resource)?.bytes(resource)?.also { require(it >= 0) { "Negative resource size" } }
        }

    public suspend fun stop(resource: PartitionResource): Boolean =
        locked {
            if (handler(resource) == null) return@locked false
            closeActive(resource)
            true
        }

    public suspend fun stopAll(partitionKey: String): Unit =
        locked {
            require(partitionPattern.matches(partitionKey))
            stoppedPartitions.add(partitionKey)
            active.keys.filter { it.partitionKey == partitionKey }.forEach { closeActive(it) }
        }

    public suspend fun clear(resource: PartitionResource): Boolean =
        locked {
            if (handler(resource) == null) return@locked false
            closeActive(resource)
            val owner = handler(resource) ?: return@locked false
            owner.clear(resource)
            true
        }

    private suspend fun closeActive(resource: PartitionResource) {
        stopped.add(resource)
        val callbacks = active[resource] ?: return
        while (callbacks.isNotEmpty()) {
            callbacks.last().invoke()
            callbacks.removeAt(callbacks.lastIndex)
        }
        active.remove(resource)
    }

    private fun ensureWritable(resource: PartitionResource) {
        check(resource !in stopped && resource.partitionKey !in stoppedPartitions) { "Partition resource has stopped" }
    }

    private fun handler(resource: PartitionResource): ResourceHandler? {
        if (resource !in readIndex()) return null
        return handlers[resource.category to resource.logicalId]?.takeIf { it.owns(resource) }
    }

    private suspend fun <T> locked(block: suspend () -> T): T =
        withContext(Dispatchers.IO) {
            mutex.withLock { block() }
        }

    private fun readIndex(): MutableSet<PartitionResource> {
        val bytes =
            try {
                index.readFully()
            } catch (error: FileNotFoundException) {
                if (index.baseFile.exists()) throw error
                return mutableSetOf()
            }
        val rows = JSONArray(bytes.toString(Charsets.UTF_8))
        return (0 until rows.length()).mapTo(mutableSetOf()) {
            val fields = rows.getJSONArray(it)
            PartitionResource(fields.getString(0), fields.getString(1), fields.getString(2), fields.getString(3))
        }
    }

    private fun writeIndex(resources: Set<PartitionResource>) {
        val rows = JSONArray()
        resources.forEach { rows.put(JSONArray(listOf(it.environmentId, it.partitionKey, it.category, it.logicalId))) }
        val output = index.startWrite()
        try {
            output.write(rows.toString().toByteArray())
            index.finishWrite(output)
        } catch (error: IOException) {
            index.failWrite(output)
            throw error
        }
    }
}
