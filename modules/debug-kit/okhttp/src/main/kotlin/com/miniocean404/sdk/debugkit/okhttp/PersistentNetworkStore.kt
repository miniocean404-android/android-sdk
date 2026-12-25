package com.miniocean404.sdk.debugkit.okhttp

import android.content.Context
import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import com.miniocean404.sdk.debugkit.core.network.CaptureGenerationStore
import com.miniocean404.sdk.debugkit.core.network.DEFAULT_BODY_LIMIT_BYTES
import com.miniocean404.sdk.debugkit.core.network.MAX_BODY_LIMIT_BYTES
import com.miniocean404.sdk.debugkit.core.network.MIN_BODY_LIMIT_BYTES
import com.miniocean404.sdk.debugkit.core.network.NETWORK_RECORD_LIMIT
import com.miniocean404.sdk.debugkit.core.network.NetworkRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException

internal data class CaptureOptions(
    val enabled: Boolean = true,
    val count: Int = NETWORK_RECORD_LIMIT,
    val bodyBytes: Int = DEFAULT_BODY_LIMIT_BYTES,
    val diskBytes: Long = 16L * 1024 * 1024,
) {
    init {
        require(count > 0 && bodyBytes in MIN_BODY_LIMIT_BYTES..MAX_BODY_LIMIT_BYTES && diskBytes >= 128)
    }

    fun encode(): String =
        buildJsonObject {
            put("version", 1)
            put("enabled", enabled)
            put("count", count)
            put("bodyBytes", bodyBytes)
            put("diskBytes", diskBytes)
        }.toString()

    companion object {
        fun decode(raw: String): CaptureOptions {
            val values = Json.parseToJsonElement(raw).jsonObject
            require(values.getValue("version").jsonPrimitive.int == 1)
            return CaptureOptions(
                values.getValue("enabled").jsonPrimitive.boolean,
                values.getValue("count").jsonPrimitive.int,
                values.getValue("bodyBytes").jsonPrimitive.int,
                values.getValue("diskBytes").jsonPrimitive.long,
            )
        }
    }
}

/** Construct and initialize once in the business process, before binding to DebugNetwork. */
public class PersistentNetworkStore(
    context: Context,
) : CaptureGenerationStore {
    private val app = context.applicationContext ?: context
    private val prefs = DebugPreferenceStore(app)
    private val directory by lazy { File(app.noBackupFilesDir, "debug-kit") }
    private val legacy by lazy { File(app.filesDir, "network-records.json") }
    private val isolated by lazy { File(directory, "legacy-network-records.json") }
    private val archive by lazy { NetworkHistoryFile(directory, legacy) }
    private val lock = Mutex()
    private val writer = CoroutineScope(Dispatchers.Unconfined)
    private var options = CaptureOptions()
    private var ready = false
    private val current = MutableStateFlow(emptyList<NetworkRecord>())
    private val active = MutableStateFlow(false)
    private val body = MutableStateFlow(options.bodyBytes)
    private val count = MutableStateFlow(options.count)
    private val disk = MutableStateFlow(options.diskBytes)
    private val problem = MutableStateFlow<String?>(null)

    override val records: StateFlow<List<NetworkRecord>> = current.asStateFlow()
    override val enabled: StateFlow<Boolean> = active.asStateFlow()

    @Volatile
    override var captureGeneration: Long = 0L
        private set

    override val bodyLimitBytes: StateFlow<Int> = body.asStateFlow()
    override val debugAvailable: Boolean = true
    public val recordLimit: StateFlow<Int> = count.asStateFlow()
    public val diskLimitBytes: StateFlow<Long> = disk.asStateFlow()
    public val diagnostic: StateFlow<String?> = problem.asStateFlow()
    private val pendingImport = MutableStateFlow(false)
    public val hasIsolatedHistory: StateFlow<Boolean> = pendingImport.asStateFlow()
    public val legacyImportFailed: Boolean get() = archive.importingLegacy

    public suspend fun isolateLegacyHistory(): Unit =
        serialized("隔离旧抓包记录") {
            check(!ready && archive.importingLegacy)
            if (isolated.exists() || !legacy.renameTo(isolated)) throw NetworkHistoryException("无法保留旧记录原件")
            pendingImport.value = true
        }

    public fun retryLegacyImport() {
        submit("重新导入旧抓包记录") {
            if (pendingImport.value) {
                current.value = NetworkHistoryFile(directory, isolated).restore(options)
                pendingImport.value = false
                problem.value = null
            }
        }
    }

    public suspend fun initialize(): Unit =
        serialized("恢复或迁移网络记录") {
            if (ready) return@serialized
            val old = File(app.filesDir, "network-record-settings.json")
            val stored = prefs.read(PREF_KEY)
            val loaded =
                when {
                    stored != null -> {
                        CaptureOptions.decode(stored)
                    }

                    old.exists() -> {
                        val legacy = Json.parseToJsonElement(old.readText()).jsonObject
                        CaptureOptions(
                            enabled = legacy["enabled"]?.jsonPrimitive?.boolean ?: true,
                            bodyBytes = legacy["bodyLimitBytes"]?.jsonPrimitive?.int ?: DEFAULT_BODY_LIMIT_BYTES,
                        ).also { prefs.write(PREF_KEY, it.encode()) }
                    }

                    else -> {
                        CaptureOptions()
                    }
                }
            val restored = archive.restore(loaded)
            pendingImport.value = isolated.exists()
            if (old.exists() && !old.delete()) throw IOException("无法清理旧版抓包设置")
            current.value = restored
            publish(loaded)
            ready = true
        }

    override fun append(record: NetworkRecord): Unit = enqueueRecord(record, null)

    override fun appendIfCurrent(
        record: NetworkRecord,
        generation: Long,
    ): Unit = enqueueRecord(record, generation)

    private fun enqueueRecord(
        record: NetworkRecord,
        generation: Long?,
    ) {
        submit("保存网络记录") {
            if (options.enabled && (generation == null || generation == captureGeneration)) {
                current.value = archive.write(listOf(record) + current.value, options)
            }
        }
    }

    override fun clear() {
        submit("清空网络记录") { current.value = archive.write(emptyList(), options) }
    }

    public suspend fun clearPartition(key: String): Unit =
        serialized("清理分区网络记录") {
            check(ready && key.isNotBlank())
            current.value = archive.write(current.value.filterNot { it.partitionKey == key }, options)
        }

    public suspend fun bytes(key: String): Long =
        serialized("读取分区网络记录大小") {
            check(ready && key.isNotBlank())
            archive.bytes(current.value, key)
        }

    override fun setPersistenceEnabled(enabled: Boolean) {
        submit("修改抓包开关") { update(options.copy(enabled = enabled)) }
    }

    override fun setBodyLimit(bytes: Int) {
        submit("修改正文限额") { update(options.copy(bodyBytes = bytes.coerceIn(MIN_BODY_LIMIT_BYTES, MAX_BODY_LIMIT_BYTES))) }
    }

    public fun setLimits(
        recordCount: Int,
        bodyBytes: Int,
        diskBytes: Long,
    ) {
        submit("修改抓包限额") { update(options.copy(count = recordCount, bodyBytes = bodyBytes, diskBytes = diskBytes)) }
    }

    private suspend fun update(next: CaptureOptions) {
        if (!options.enabled && next.enabled) current.value = archive.write(emptyList(), options)
        prefs.write(PREF_KEY, next.encode())
        if (!next.enabled) current.value = emptyList()
        publish(next)
        current.value = archive.write(current.value, options)
    }

    private fun publish(value: CaptureOptions) {
        options = value
        if (!active.value && value.enabled) captureGeneration++
        active.value = value.enabled
        count.value = value.count
        disk.value = value.diskBytes
        body.value = value.bodyBytes
    }

    // Acquire or queue at the call site so clear cannot overtake older pending writes.
    private fun submit(
        operation: String,
        action: suspend () -> Unit,
    ) {
        writer.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                serialized(operation) {
                    check(ready)
                    action()
                }
            } catch (_: IOException) {
                // The public diagnostic flow reports asynchronous failures to the inspector.
            }
        }
    }

    private suspend fun <T> serialized(
        operation: String,
        action: suspend () -> T,
    ): T =
        lock.withLock {
            withContext(Dispatchers.IO) {
                try {
                    action()
                } catch (failure: kotlinx.coroutines.CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    // Parser and OS exception messages can contain legacy plaintext.
                    val reason = if (failure is NetworkHistoryException) failure.message else failure.javaClass.simpleName
                    val message = "$operation 失败（$reason），请检查存储空间和文件格式后重试"
                    problem.value = message
                    throw IOException(message, failure)
                }
            }
        }

    private companion object {
        const val PREF_KEY = "network.capture.v1"
    }
}
