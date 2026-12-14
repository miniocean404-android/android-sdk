package com.miniocean404.sdk.shared.network

/**
 * 单次尝试。
 */
public data class NetworkAttempt(
    val url: String,
    val statusCode: Int?,
    val failureStage: NetworkFailureStage?,
    val isRedirectHop: Boolean = false,
)

/**
 * 从多次尝试中提取重定向链。只保留成功的 3xx 跳转，避免把 TLS 失败当作重定向。
 *
 * @param attempts 按发生顺序排列的尝试
 * @returns 重定向目标列表
 */
public fun redirectChainOf(attempts: List<NetworkAttempt>): List<String> =
    attempts.filter(NetworkAttempt::isRedirectHop).map(NetworkAttempt::url)

/**
 * 重试次数 = 总尝试次数减一。
 *
 * @param attempts 按发生顺序排列的尝试
 * @returns 重试次数
 */
public fun retryCountOf(attempts: List<NetworkAttempt>): Int = (attempts.size - 1).coerceAtLeast(0)

/**
 * 取最后一次尝试的失败阶段。
 *
 * @param attempts 按发生顺序排列的尝试
 * @returns 最后一次失败阶段，全部成功时为 `null`
 */
public fun failureStageOf(attempts: List<NetworkAttempt>): NetworkFailureStage? = attempts.lastOrNull()?.failureStage
