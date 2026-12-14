package com.miniocean404.sdk.fileserver

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 单条静态服务访问记录。
 */
public data class AccessLogEntry(
    val timestampMillis: Long,
    val ip: String,
    val method: String,
    val path: String,
    val statusCode: Int,
)

/**
 * 日志筛选条件。空字符串表示不限制。
 */
public data class AccessLogFilter(
    val ip: String = "",
    val path: String = "",
    val statusCode: String = "",
    val timeFrom: String = "",
    val timeTo: String = "",
)

/**
 * 静态服务访问日志，只保留最近 [MAX_ENTRIES] 条。
 *
 * 该类不写入 debug 网络记录，两者在数据层保持隔离。
 */
public class AccessLogStore(
    private val capacity: Int = MAX_ENTRIES,
) {
    private val entries = ArrayDeque<AccessLogEntry>()

    /**
     * 追加一条日志，超出容量时淘汰最旧记录。
     *
     * @param entry 已完成的请求记录
     */
    @Synchronized
    public fun append(entry: AccessLogEntry) {
        if (capacity <= 0) return
        if (entries.size == capacity) entries.removeFirst()
        entries.addLast(entry)
    }

    /**
     * 返回当前快照，按时间从新到旧。
     */
    @Synchronized
    public fun snapshot(): List<AccessLogEntry> = entries.toList().asReversed()

    /**
     * 清空日志。
     */
    @Synchronized
    public fun clear(): Unit = entries.clear()

    public companion object {
        public const val MAX_ENTRIES: Int = 500
    }
}

/**
 * 按 IP、路径、状态码和时间范围筛选日志。
 *
 * @param entries 原始日志
 * @param filter 筛选条件
 * @returns 符合全部条件的新列表
 */
public fun filterAccessLogs(
    entries: List<AccessLogEntry>,
    filter: AccessLogFilter,
): List<AccessLogEntry> {
    val ipQuery = filter.ip.trim().lowercase()
    val pathQuery = filter.path.trim().lowercase()
    val codeQuery = filter.statusCode.trim()
    val from = parseFilterTime(filter.timeFrom)
    val to = parseFilterTime(filter.timeTo)
    return entries.filter { entry ->
        (ipQuery.isEmpty() || entry.ip.lowercase().contains(ipQuery)) &&
            (pathQuery.isEmpty() || entry.path.lowercase().contains(pathQuery)) &&
            (codeQuery.isEmpty() || entry.statusCode.toString() == codeQuery) &&
            (from == null || entry.timestampMillis >= from) &&
            (to == null || entry.timestampMillis <= to)
    }
}

/**
 * 格式化访问日志时间，供界面展示。
 *
 * @param timestampMillis 毫秒时间戳
 */
public fun formatLogTime(timestampMillis: Long): String =
    DateTimeFormatter
        .ofPattern("MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(timestampMillis))

private fun parseFilterTime(value: String): Long? {
    if (value.isBlank()) return null
    return runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
}
