package com.miniocean404.sdk.player.ui.env

import com.miniocean404.sdk.player.PlayerEnv
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 使用宿主 HTTP 客户端，保留上游弹幕 API 的请求标签和取消语义。 */
internal object PlayerHttp {
    fun client(timeoutMs: Long): OkHttpClient =
        requireNotNull(PlayerEnv.httpClient)
            .newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()

    fun newCall(
        client: OkHttpClient,
        url: String,
        tag: String,
    ): Call =
        client.newCall(
            Request
                .Builder()
                .url(url)
                .tag(String::class.java, tag)
                .build(),
        )

    fun newCall(
        url: String,
        tag: String,
    ): Call = newCall(requireNotNull(PlayerEnv.httpClient), url, tag)

    fun newCall(
        url: String,
        body: RequestBody,
        tag: String,
    ): Call =
        requireNotNull(PlayerEnv.httpClient)
            .newCall(
                Request
                    .Builder()
                    .url(url)
                    .tag(String::class.java, tag)
                    .post(body)
                    .build(),
            )

    fun toBody(params: Map<String, String>): RequestBody =
        FormBody
            .Builder()
            .apply {
                params.forEach { (key, value) -> add(key, value) }
            }.build()

    fun cancel(tag: String) {
        val dispatcher = requireNotNull(PlayerEnv.httpClient).dispatcher
        (dispatcher.queuedCalls() + dispatcher.runningCalls())
            .filter {
                it.request().tag(String::class.java) == tag
            }.forEach { it.cancel() }
    }

    suspend fun get(
        url: String,
        params: Map<String, String>,
    ): String {
        val target =
            url
                .toHttpUrl()
                .newBuilder()
                .apply {
                    params.forEach { (name, value) -> addQueryParameter(name, value) }
                }.build()
        val call = requireNotNull(PlayerEnv.httpClient).newCall(Request.Builder().url(target).build())
        return await(call).use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}，地址：$target，响应：${body.take(512)}")
            body
        }
    }

    suspend fun await(call: Call): Response =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        if (continuation.isActive) continuation.resume(response) else response.close()
                    }
                },
            )
        }
}
