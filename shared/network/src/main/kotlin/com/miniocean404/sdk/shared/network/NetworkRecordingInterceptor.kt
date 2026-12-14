package com.miniocean404.sdk.shared.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.UUID

private const val MAX_CAPTURE_BYTES = 2 * 1024 * 1024

/**
 * 只观测本应用 OkHttp 的拦截器。release 使用 [NoOpNetworkInterceptor] 或完全不安装。
 */
public class NetworkRecordingInterceptor(
    private val store: NetworkRecordStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : Interceptor {
    private var nextId = 1L

    override fun intercept(chain: Interceptor.Chain): Response {
        if (!store.debugAvailable || !store.enabled.value) {
            return chain.proceed(chain.request())
        }
        val request = chain.request()
        val startedAt = System.currentTimeMillis()
        val startNanos = System.nanoTime()
        val logicalRequestId = UUID.randomUUID().toString().take(8)
        val requestHeaders = request.headers.toRecordHeaders()
        val requestBody = readAndRestoreRequestBody(request)
        val bodyLimit = store.bodyLimitBytes.value
        val requestBodyText = requestBody?.let { truncateBody(it, bodyLimit) }
        return try {
            val response = chain.proceed(request)
            val responseBodyCapture = peekResponseBody(response, bodyLimit)
            val redirectTargets = buildRedirectChain(response)
            val hopCount = redirectTargets.size
            val elapsed = (System.nanoTime() - startNanos) / 1_000_000
            val record =
                completeRecord(
                    draft =
                        NetworkRecordDraft(
                            logicalRequestId = logicalRequestId,
                            method = request.method,
                            url = request.url.toString(),
                            requestHeaders = requestHeaders,
                            responseHeaders = response.headers.toRecordHeaders(),
                            requestBody = requestBodyText?.text,
                            responseBody = responseBodyCapture?.text,
                            requestBodyTruncated = requestBodyText?.truncated ?: false,
                            responseBodyTruncated = responseBodyCapture?.truncated ?: false,
                            statusCode = response.code,
                            durationMillis = elapsed,
                            redirectChain = redirectTargets,
                            retryCount = (hopCount - 1).coerceAtLeast(0),
                            attemptCount = hopCount.coerceAtLeast(1),
                        ),
                    id = nextId++,
                    startedAtMillis = startedAt,
                )
            scope.launch { store.append(record) }
            response
        } catch (error: IOException) {
            val elapsed = (System.nanoTime() - startNanos) / 1_000_000
            val record =
                completeRecord(
                    draft =
                        NetworkRecordDraft(
                            logicalRequestId = logicalRequestId,
                            method = request.method,
                            url = request.url.toString(),
                            requestHeaders = requestHeaders,
                            requestBody = requestBodyText?.text,
                            requestBodyTruncated = requestBodyText?.truncated ?: false,
                            durationMillis = elapsed,
                            redirectChain = emptyList(),
                            retryCount = 0,
                            attemptCount = 1,
                            failureStage = mapFailureStage(error),
                            errorMessage = error.message ?: error.javaClass.simpleName,
                        ),
                    id = nextId++,
                    startedAtMillis = startedAt,
                )
            scope.launch { store.append(record) }
            throw error
        }
    }
}

/**
 * release 版本使用的 no-op 拦截器，保证行为与未接入一致。
 */
public object NoOpNetworkInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())
}

/**
 * 把请求 Body 读取为字符串并恢复原 Buffer，避免影响真实发送。
 *
 * @param request 当前请求
 * @returns Body 文本；无 Body 时为 `null`
 */
private fun readAndRestoreRequestBody(request: okhttp3.Request): String? {
    val body = request.body ?: return null
    return runCatching {
        val buffer = Buffer()
        body.writeTo(buffer)
        buffer.readUtf8()
    }.getOrNull()
}

/**
 * 在不消费调用方响应的前提下读取响应 Body 的副本。
 *
 * @param response 原始响应
 * @param limitBytes Body 截断上限
 * @returns 截断后的文本；读取失败时为 `null`
 */
private fun peekResponseBody(
    response: Response,
    limitBytes: Int,
): TruncatedText? {
    val body = response.body
    val source = body.source()
    return runCatching {
        source.request(MAX_CAPTURE_BYTES.toLong())
        val bytes = source.buffer.clone().readByteArray()
        if (bytes.size > MAX_CAPTURE_BYTES) bytes.copyOf(MAX_CAPTURE_BYTES) else bytes
    }.getOrNull()?.let { bytes ->
        truncateBody(String(bytes, Charsets.UTF_8), limitBytes)
    }
}

private fun Headers.toRecordHeaders(): List<NetworkHeader> =
    names().flatMap { name -> values(name).map { value -> NetworkHeader(name, value) } }

/**
 * 从带重定向标记的响应中提取跳转链。OkHttp 在跟随重定向后保留 `priorResponse`。
 *
 * @param response 最终响应
 * @returns 按发生顺序排列的重定向目标
 */
private fun buildRedirectChain(response: Response): List<String> {
    val chain = mutableListOf<String>()
    var current: Response? = response
    while (current != null) {
        val previous = current.priorResponse ?: break
        val target =
            redirectTarget(
                statusCode = previous.code,
                location = previous.header("Location"),
                currentUrl = previous.request.url.toString(),
            )
        if (target != null) chain += target
        current = previous
    }
    return chain.reversed()
}
