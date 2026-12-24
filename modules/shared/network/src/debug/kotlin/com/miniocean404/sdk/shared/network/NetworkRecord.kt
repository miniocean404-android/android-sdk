package com.miniocean404.sdk.shared.network

public typealias NetworkFailureStage = com.miniocean404.sdk.debugkit.core.network.NetworkFailureStage

public typealias NetworkHeader = com.miniocean404.sdk.debugkit.core.network.NetworkHeader

public typealias NetworkRecord = com.miniocean404.sdk.debugkit.core.network.NetworkRecord

/**
 * 新记录的待写入形态，ID 与时间由外壳层补齐。
 */
public data class NetworkRecordDraft(
    val logicalRequestId: String,
    val method: String,
    val url: String,
    val requestHeaders: List<NetworkHeader>,
    val responseHeaders: List<NetworkHeader> = emptyList(),
    val requestBody: String? = null,
    val responseBody: String? = null,
    val requestBodyTruncated: Boolean = false,
    val responseBodyTruncated: Boolean = false,
    val statusCode: Int? = null,
    val durationMillis: Long = 0L,
    val redirectChain: List<String> = emptyList(),
    val retryCount: Int = 0,
    val attemptCount: Int = 1,
    val failureStage: NetworkFailureStage? = null,
    val errorMessage: String? = null,
)

/**
 * 把草稿补全为可持久化记录。
 *
 * @param draft 尚未带 ID 与时间戳的记录
 * @param id 递增记录 ID
 * @param startedAtMillis 请求开始时间
 * @returns 不可变记录
 */
public fun completeRecord(
    draft: NetworkRecordDraft,
    id: Long,
    startedAtMillis: Long,
): NetworkRecord =
    NetworkRecord(
        id = id,
        logicalRequestId = draft.logicalRequestId,
        method = draft.method,
        url = draft.url,
        requestHeaders = draft.requestHeaders,
        responseHeaders = draft.responseHeaders,
        requestBody = draft.requestBody,
        responseBody = draft.responseBody,
        requestBodyTruncated = draft.requestBodyTruncated,
        responseBodyTruncated = draft.responseBodyTruncated,
        statusCode = draft.statusCode,
        durationMillis = draft.durationMillis,
        startedAtMillis = startedAtMillis,
        redirectChain = draft.redirectChain,
        retryCount = draft.retryCount,
        attemptCount = draft.attemptCount,
        failureStage = draft.failureStage,
        errorMessage = draft.errorMessage,
    )
