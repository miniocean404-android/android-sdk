package com.miniocean404.sdk.debugkit.core.network

import kotlinx.serialization.Serializable

/**
 * 失败阶段。按请求生命周期划分，便于用户判断是网络、服务端还是解析问题。
 */
@Serializable
public enum class NetworkFailureStage {
    Dns,
    Connect,
    Tls,
    Send,
    AwaitResponse,
    ReadBody,
    Redirect,
    Cancelled,
    Unknown,
}

/**
 * 一条 HTTP 头。
 */
@Serializable
public data class NetworkHeader(
    public val name: String,
    public val value: String,
)

/**
 * 被记录的单次 HTTP 交换。逻辑请求 ID 在重试与重定向之间保持不变。
 */
@Serializable
public data class NetworkRecord(
    public val id: Long,
    public val logicalRequestId: String,
    public val method: String,
    public val url: String,
    public val requestHeaders: List<NetworkHeader>,
    public val responseHeaders: List<NetworkHeader>,
    public val requestBody: String?,
    public val responseBody: String?,
    public val requestBodyTruncated: Boolean,
    public val responseBodyTruncated: Boolean,
    public val statusCode: Int?,
    public val durationMillis: Long,
    public val startedAtMillis: Long,
    public val redirectChain: List<String>,
    public val retryCount: Int,
    public val attemptCount: Int,
    public val failureStage: NetworkFailureStage?,
    public val errorMessage: String?,
    public val environmentId: String? = null,
    public val partitionKey: String? = null,
    public val mockRuleName: String? = null,
) {
    public val failed: Boolean
        get() = failureStage != null || statusCode == null || statusCode >= 400
}
