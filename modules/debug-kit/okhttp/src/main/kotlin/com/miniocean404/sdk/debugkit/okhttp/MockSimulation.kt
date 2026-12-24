package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.mock.MockFailure
import com.miniocean404.sdk.debugkit.core.mock.MockRule
import okhttp3.Call
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

internal fun simulateMock(
    rule: MockRule,
    call: Call,
) {
    val start = System.nanoTime()
    while (true) {
        if (call.isCanceled()) throw IOException("Mock 请求已取消")
        val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        val remaining = rule.delayMillis - elapsed
        if (remaining <= 0) break
        // OkHttp cancellation does not interrupt an application interceptor's thread.
        try {
            Thread.sleep(minOf(remaining, 25L))
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Mock 延迟被中断").apply { initCause(interrupted) }
        }
    }
    when (rule.failure) {
        MockFailure.NONE -> Unit
        MockFailure.TIMEOUT -> throw SocketTimeoutException("Mock 模拟响应超时")
        MockFailure.OFFLINE -> throw ConnectException("Mock 模拟断网")
    }
}
