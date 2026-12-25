package com.miniocean404.sdk.debugkit.core.network

import kotlinx.coroutines.flow.StateFlow

/**
 * 调试工具和兼容检查器共享的记录存储。
 */
public interface NetworkRecordStore {
    public val records: StateFlow<List<NetworkRecord>>
    public val enabled: StateFlow<Boolean>
    public val bodyLimitBytes: StateFlow<Int>

    public val debugAvailable: Boolean

    /**
     * 追加一条已完成记录；超过上限时淘汰最旧记录。
     *
     * @param record 已补全的记录
     */
    public fun append(record: NetworkRecord)

    /**
     * 关闭或开启持久化。关闭时清空已存记录。
     *
     * @param enabled 是否持久化
     */
    public fun setPersistenceEnabled(enabled: Boolean)

    /**
     * 调整 Body 截断上限。
     *
     * @param bytes 新的字节上限
     */
    public fun setBodyLimit(bytes: Int)

    /**
     * 清空全部记录。
     */
    public fun clear()
}

/** Stores that can discard in-flight requests when capture is turned off and on again. */
public interface CaptureGenerationStore : NetworkRecordStore {
    /** Changes before each transition from disabled to enabled. */
    public val captureGeneration: Long

    /** Check the generation and enabled flag in the same critical section as the write. */
    public fun appendIfCurrent(
        record: NetworkRecord,
        generation: Long,
    )
}
