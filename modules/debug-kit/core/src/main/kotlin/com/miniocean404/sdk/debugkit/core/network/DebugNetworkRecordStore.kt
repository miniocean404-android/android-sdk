package com.miniocean404.sdk.debugkit.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * debug 存储的持久化端口。实现可写文件或 DataStore，测试可注入内存实现。
 */
public interface NetworkRecordPersistence {
    /**
     * 读取已持久化的记录。
     *
     * @returns 从新到旧排列的记录
     */
    public fun load(): List<NetworkRecord>

    /**
     * 覆盖保存当前记录。
     *
     * @param records 需要保存的记录
     */
    public fun save(records: List<NetworkRecord>)

    /**
     * 读取持久化开关。
     *
     * @returns 是否启用持久化
     */
    public fun loadEnabled(): Boolean

    /**
     * 保存持久化开关。
     *
     * @param enabled 是否启用
     */
    public fun saveEnabled(enabled: Boolean)

    /**
     * 读取 Body 上限。
     *
     * @returns 已保存的字节上限
     */
    public fun loadBodyLimit(): Int

    /**
     * 保存 Body 上限。
     *
     * @param bytes 字节上限
     */
    public fun saveBodyLimit(bytes: Int)
}

/**
 * 内存持久化，仅用于测试和降级。
 */
public class InMemoryNetworkRecordPersistence(
    initialRecords: List<NetworkRecord> = emptyList(),
    initialEnabled: Boolean = true,
    initialBodyLimit: Int = DEFAULT_BODY_LIMIT_BYTES,
) : NetworkRecordPersistence {
    private var storedRecords = initialRecords
    private var storedEnabled = initialEnabled
    private var storedBodyLimit = initialBodyLimit

    override fun load(): List<NetworkRecord> = storedRecords

    override fun save(records: List<NetworkRecord>) {
        storedRecords = records
    }

    override fun loadEnabled(): Boolean = storedEnabled

    override fun saveEnabled(enabled: Boolean) {
        storedEnabled = enabled
    }

    override fun loadBodyLimit(): Int = storedBodyLimit

    override fun saveBodyLimit(bytes: Int) {
        storedBodyLimit = bytes
    }
}

/**
 * debug 网络记录仓库。所有修改都在单线程内串行化，界面只读 StateFlow。
 */
public class DebugNetworkRecordStore(
    private val persistence: NetworkRecordPersistence,
    override val debugAvailable: Boolean = true,
) : CaptureGenerationStore {
    private val loadedRecords =
        persistence
            .load()
            .sortedByDescending(NetworkRecord::startedAtMillis)
            .take(NETWORK_RECORD_LIMIT)
    private val _records = MutableStateFlow(loadedRecords)
    override val records: StateFlow<List<NetworkRecord>> = _records.asStateFlow()
    private val _enabled = MutableStateFlow(persistence.loadEnabled())
    override val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    @Volatile
    override var captureGeneration: Long = 0L
        private set

    private val _bodyLimitBytes =
        MutableStateFlow(
            persistence.loadBodyLimit().coerceIn(MIN_BODY_LIMIT_BYTES, MAX_BODY_LIMIT_BYTES),
        )
    override val bodyLimitBytes: StateFlow<Int> = _bodyLimitBytes.asStateFlow()

    @Synchronized
    override fun append(record: NetworkRecord) {
        if (!_enabled.value) return
        val updated = retainRecentRecords(_records.value, record, NETWORK_RECORD_LIMIT)
        _records.value = updated
        persistence.save(updated)
    }

    @Synchronized
    override fun appendIfCurrent(
        record: NetworkRecord,
        generation: Long,
    ) {
        if (captureGeneration == generation) append(record)
    }

    @Synchronized
    override fun setPersistenceEnabled(enabled: Boolean) {
        if (!_enabled.value && enabled) captureGeneration++
        _enabled.value = enabled
        if (!enabled) {
            _records.value = emptyList()
            persistence.save(emptyList())
        }
        persistence.saveEnabled(enabled)
    }

    @Synchronized
    override fun setBodyLimit(bytes: Int) {
        val safe = bytes.coerceIn(MIN_BODY_LIMIT_BYTES, MAX_BODY_LIMIT_BYTES)
        _bodyLimitBytes.value = safe
        persistence.saveBodyLimit(safe)
    }

    @Synchronized
    override fun clear() {
        _records.value = emptyList()
        persistence.save(emptyList())
    }
}

/**
 * 持久化上限。超过后按时间淘汰最旧记录。
 */
public const val NETWORK_RECORD_LIMIT: Int = 1000

/**
 * Body 默认截断上限。用户可在页面中调整。
 */
public const val DEFAULT_BODY_LIMIT_BYTES: Int = 8 * 1024

/**
 * 允许的最小截断上限，避免用户设置成 0 造成完全不可读。
 */
public const val MIN_BODY_LIMIT_BYTES: Int = 512

/**
 * 允许的最大截断上限。
 */
public const val MAX_BODY_LIMIT_BYTES: Int = 128 * 1024

/**
 * 把新记录并入列表并保留最近 [limit] 条。
 *
 * @param existing 现有记录，按从新到旧排列
 * @param record 新完成的记录
 * @param limit 最大保留条数
 * @returns 新的列表，不修改入参
 */
public fun retainRecentRecords(
    existing: List<NetworkRecord>,
    record: NetworkRecord,
    limit: Int = NETWORK_RECORD_LIMIT,
): List<NetworkRecord> {
    require(limit > 0) { "网络记录上限必须为正数，收到 $limit" }
    return (listOf(record) + existing)
        .sortedByDescending { it.startedAtMillis }
        .take(limit)
}
