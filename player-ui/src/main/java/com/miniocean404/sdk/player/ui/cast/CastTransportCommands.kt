package com.miniocean404.sdk.player.ui.cast

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

internal class CastTransportCommands {
    private val writing = Mutex()

    /** Cling 收到线程中断时会取消本次 HTTP 请求。等它退出后才允许其他会话写入接收端。 */
    suspend fun run(
        timeoutMs: Long,
        send: (checkActive: () -> Unit) -> String,
    ): String? =
        withTimeoutOrNull(timeoutMs) {
            val context = currentCoroutineContext()
            writing.withLock {
                runInterruptible(Dispatchers.IO) {
                    context.ensureActive()
                    send { context.ensureActive() }
                }
            }
        }
}
