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
