package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.CaptureGenerationStore
import com.miniocean404.sdk.debugkit.core.network.NetworkFailureStage
import com.miniocean404.sdk.debugkit.core.network.NetworkHeader
import com.miniocean404.sdk.debugkit.core.network.NetworkRecord
import com.miniocean404.sdk.debugkit.core.network.NetworkRecordStore
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException

internal class ExchangeTrace(
    val captureActive: () -> Boolean,
) {
    var mockRuleName: String? = null
    var attempts = 0
    var redirectPending = false
    val redirects = mutableListOf<String>()
    var sentHeaders = emptyList<NetworkHeader>()
}

internal object WireCapture : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val trace = request.tag(ExchangeTrace::class.java) ?: return chain.proceed(request)
        if (!trace.captureActive()) return chain.proceed(request)
        trace.attempts++
        if (trace.redirectPending) trace.redirects += SafeNetworkCapture.url(request.url)
        trace.redirectPending = false
        if (trace.attempts == 1) trace.sentHeaders = SafeNetworkCapture.headers(request.headers)
        return chain.proceed(request).also {
            trace.redirectPending = it.isRedirect && it.header("Location") != null
        }
    }
}

public class NetworkRecordingInterceptor(
    private val store: NetworkRecordStore? = null,
    private val environmentId: String? = null,
    private val partitionKey: String? = null,
    internal val captureOnly: Boolean = false,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val target = store ?: DebugNetwork.store
        val request = chain.request()
        val source = request.tag(EnvironmentSnapshot::class.java)
        val generationStore = target as? CaptureGenerationStore
        val generation = generationStore?.captureGeneration ?: 0L

        fun captureActive() = target.enabled.value && (generationStore == null || generationStore.captureGeneration == generation)

        if (!target.debugAvailable || !captureActive()) return chain.proceed(request)
        val started = System.currentTimeMillis()
        val startNanos = System.nanoTime()
        val trace = ExchangeTrace(::captureActive)
        val tagged = request.newBuilder().tag(ExchangeTrace::class.java, trace).build()
        val limit = target.bodyLimitBytes.value
        val id = UUID.randomUUID()
        val body = SafeNetworkCapture.requestBody(request, limit)

        fun finish(
            response: Response?,
            failure: NetworkFailureStage?,
            received: CapturedBody? = null,
        ) {
            if (!captureActive()) return
            val record =
                NetworkRecord(
                    id = id.leastSignificantBits,
                    logicalRequestId = id.toString(),
                    method = NetworkRedaction.text(request.method),
                    url = SafeNetworkCapture.url(request.url),
                    requestHeaders = trace.sentHeaders,
                    responseHeaders = response?.let { SafeNetworkCapture.headers(it.headers) }.orEmpty(),
                    requestBody = body.text,
                    responseBody = received?.text,
                    requestBodyTruncated = body.truncated,
                    responseBodyTruncated = received?.truncated == true,
                    statusCode = response?.code,
                    durationMillis = (System.nanoTime() - startNanos) / 1_000_000,
                    startedAtMillis = started,
                    redirectChain = trace.redirects.toList(),
                    retryCount = (trace.attempts - trace.redirects.size - 1).coerceAtLeast(0),
                    attemptCount = trace.attempts,
                    failureStage = failure,
                    errorMessage = failure?.name,
                    environmentId = (environmentId ?: source?.environmentId)?.let(NetworkRedaction::label),
                    partitionKey = (partitionKey ?: source?.partitionKey)?.let(NetworkRedaction::label),
                    mockRuleName = trace.mockRuleName?.let(NetworkRedaction::label),
                )
            if (generationStore == null) target.append(record) else generationStore.appendIfCurrent(record, generation)
        }

        val response =
            try {
                chain.proceed(tagged)
            } catch (error: IOException) {
                finish(null, failureStage(error, chain.call().isCanceled(), trace.redirectPending))
                throw error
            } catch (error: RuntimeException) {
                finish(null, if (error is CancellationException) NetworkFailureStage.Cancelled else NetworkFailureStage.Unknown)
                throw error
            }
        if (!captureActive()) return response
        val preview = SafeNetworkCapture.responseBody(response, limit)
        if (preview != null && !preview.pendingRead) {
            finish(response, null, preview)
            return response
        }
        val call = chain.call()
        return response.onBodyCompletion(preview, limit, ::captureActive) { failed, received ->
            val stage =
                when {
                    call.isCanceled() -> NetworkFailureStage.Cancelled
                    failed -> NetworkFailureStage.ReadBody
                    else -> null
                }
            finish(response, stage, received)
        }
    }
}

private fun Response.onBodyCompletion(
    preview: CapturedBody?,
    limitBytes: Int,
    captureActive: () -> Boolean,
    record: (failed: Boolean, received: CapturedBody) -> Unit,
): Response {
    val completed = AtomicBoolean()
    val length = body.contentLength()
    val type = body.contentType()
    val source =
        object : ForwardingSource(body.source()) {
            private var received = 0L
            private var prefix = if (preview == null) ByteArrayOutputStream() else null

            private fun recording(): Boolean {
                if (completed.get()) return false
                if (captureActive()) return true
                if (completed.compareAndSet(false, true)) prefix = null
                return false
            }

            private fun complete(
                failed: Boolean,
                consumed: Boolean = false,
            ) {
                if (!recording() || !completed.compareAndSet(false, true)) return
                val result =
                    when {
                        preview != null -> preview
                        consumed -> SafeNetworkCapture.responsePrefix(checkNotNull(prefix).toByteArray(), type, limitBytes)
                        else -> CapturedBody("[omitted: incomplete response]", truncated = true)
                    }
                prefix = null
                record(failed, result)
            }

            private fun <T> observe(operation: () -> T): T =
                try {
                    operation()
                } catch (error: IOException) {
                    try {
                        complete(true)
                    } catch (storeFailure: RuntimeException) {
                        error.addSuppressed(storeFailure)
                    }
                    throw error
                }

            override fun read(
                sink: Buffer,
                byteCount: Long,
            ): Long {
                val count = observe { super.read(sink, byteCount) }
                if (!recording()) return count
                if (count == -1L) {
                    val consumed = length < 0 || received == length
                    complete(failed = !consumed, consumed = consumed)
                } else {
                    prefix?.let {
                        val keep = minOf(count, limitBytes + 1L - it.size())
                        if (keep > 0) sink.copyTo(it, sink.size - count, keep)
                    }
                    received += count
                    if (received == length) complete(failed = false, consumed = true)
                }
                return count
            }

            override fun close() {
                observe { super.close() }
                complete(false)
            }
        }
    return newBuilder().body(source.buffer().asResponseBody(type, length)).build()
}

private fun failureStage(
    error: IOException,
    cancelled: Boolean,
    redirect: Boolean,
): NetworkFailureStage =
    when {
        cancelled -> NetworkFailureStage.Cancelled
        redirect -> NetworkFailureStage.Redirect
        error is UnknownHostException -> NetworkFailureStage.Dns
        error is SSLException -> NetworkFailureStage.Tls
        error is ConnectException -> NetworkFailureStage.Connect
        error is SocketTimeoutException -> NetworkFailureStage.AwaitResponse
        error is SocketException -> NetworkFailureStage.Send
        error is InterruptedIOException -> NetworkFailureStage.ReadBody
        else -> NetworkFailureStage.Unknown
    }
