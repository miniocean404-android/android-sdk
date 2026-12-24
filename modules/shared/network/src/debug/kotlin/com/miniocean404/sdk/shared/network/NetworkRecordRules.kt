package com.miniocean404.sdk.shared.network

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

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
 * 截断结果。
 */
public data class TruncatedText(
    val text: String,
    val truncated: Boolean,
)

/**
 * 按 UTF-8 字节上限截断文本，并在截断时保留可读提示。
 *
 * @param body 原始 Body；为 `null` 时视为无内容
 * @param limitBytes 字节上限
 * @returns 截断后的文本与是否发生截断
 */
public fun truncateBody(
    body: String?,
    limitBytes: Int,
): TruncatedText {
    if (body == null) return TruncatedText("", false)
    val safeLimit = limitBytes.coerceAtLeast(MIN_BODY_LIMIT_BYTES)
    val bytes = body.toByteArray(Charsets.UTF_8)
    if (bytes.size <= safeLimit) return TruncatedText(body, false)
    var end = safeLimit
    while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) {
        end -= 1
    }
    val visible = String(bytes, 0, end, Charsets.UTF_8)
    val omitted = bytes.size - end
    return TruncatedText("$visible\n… 已截断 $omitted 字节", true)
}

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

/**
 * 把 OkHttp 异常映射为用户可理解的失败阶段。
 *
 * @param error 请求失败抛出的异常
 * @returns 失败阶段
 */
public fun mapFailureStage(error: Throwable): NetworkFailureStage =
    when (error) {
        is UnknownHostException -> NetworkFailureStage.Dns
        is SSLException -> NetworkFailureStage.Tls
        is SocketTimeoutException -> NetworkFailureStage.AwaitResponse
        is java.net.ConnectException -> NetworkFailureStage.Connect
        is java.net.SocketException -> NetworkFailureStage.Send
        is java.io.InterruptedIOException -> NetworkFailureStage.ReadBody
        is kotlinx.coroutines.CancellationException -> NetworkFailureStage.Cancelled
        else -> NetworkFailureStage.Unknown
    }

/**
 * 从 OkHttp 的重定向响应里读取下一跳地址。
 *
 * @param statusCode 响应状态码
 * @param location `Location` 头
 * @param currentUrl 当前请求地址
 * @returns 下一跳地址；非重定向时为 `null`
 */
public fun redirectTarget(
    statusCode: Int,
    location: String?,
    currentUrl: String,
): String? {
    if (statusCode !in 300..399 || location.isNullOrBlank()) return null
    return runCatching {
        java.net
            .URI(currentUrl)
            .resolve(location)
            .toString()
    }.getOrElse { location }
}
