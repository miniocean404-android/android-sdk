package com.miniocean404.sdk.shared.network

import kotlinx.coroutines.flow.StateFlow

/**
 * 网络记录存储端口。release 实现只做 no-op。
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

/**
 * release 构建的 no-op 存储：不保存内容，也不暴露调试能力。
 */
public object NoOpNetworkRecordStore : NetworkRecordStore {
    override val records: StateFlow<List<NetworkRecord>> =
        kotlinx.coroutines.flow.MutableStateFlow(emptyList())
    override val enabled: StateFlow<Boolean> = kotlinx.coroutines.flow.MutableStateFlow(false)
    override val bodyLimitBytes: StateFlow<Int> =
        kotlinx.coroutines.flow.MutableStateFlow(DEFAULT_BODY_LIMIT_BYTES)
    override val debugAvailable: Boolean = false

    override fun append(record: NetworkRecord): Unit = Unit

    override fun setPersistenceEnabled(enabled: Boolean): Unit = Unit

    override fun setBodyLimit(bytes: Int): Unit = Unit

    override fun clear(): Unit = Unit
}
