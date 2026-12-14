package com.miniocean404.sdk.player.ui.cast

import com.miniocean404.sdk.player.ui.model.CastDevice
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import java.io.IOException

internal enum class CastCommand(
    val action: String,
) {
    Pause("Pause"),
    Resume("Play"),
    Stop("Stop"),
}

internal data class RemotePlayback(
    val device: CastDevice,
    val title: String,
    val paused: Boolean,
)

internal data class CastPlaybackState(
    val active: RemotePlayback?,
    val pending: Boolean,
    val commandError: String?,
    val receiverError: String?,
) {
    val error: String? get() = commandError ?: receiverError
}

private const val MAX_UNREACHABLE_CHECKS = 3

/** 页面与协议回调均在主线程进入。收到成功响应之前保留上次确认的播放状态。 */
internal class CastPlayback {
    private val confirmed = MutableStateFlow(CastPlaybackState(null, false, null, null))
    private var sessionRevision = 0L
    val state = confirmed.asStateFlow()

    fun start(
        device: CastDevice,
        title: String,
        send: ((String?) -> Unit) -> Unit,
    ) {
        end(null)
        submit(RemotePlayback(device, title, false), send)
    }

    fun control(
        command: CastCommand,
        send: ((String?) -> Unit) -> Unit,
    ) {
        val active = state.value.active ?: return
        val next =
            when (command) {
                CastCommand.Pause -> active.copy(paused = true)
                CastCommand.Resume -> active.copy(paused = false)
                CastCommand.Stop -> null
            }
        submit(next, send)
    }

    suspend fun watchReceiver(readStatus: suspend () -> Result<String>) {
        val session = sessionRevision
        var unreachableChecks = 0
        while (currentCoroutineContext().isActive && session == sessionRevision) {
            delay(1_000)
            if (session != sessionRevision) return
            val observed = state.value
            val active = observed.active ?: return
            if (observed.pending) continue
            val result = readStatus()
            // 遥控器或手机的操作可能与查询交错，只处理发起查询时仍有效的回执。
            if (session != sessionRevision || state.value !== observed) continue
            val error = result.exceptionOrNull()
            unreachableChecks = if (error is IOException) unreachableChecks + 1 else 0
            val status = result.getOrNull()
            if (unreachableChecks >= MAX_UNREACHABLE_CHECKS || status == "STOPPED" || status == "NO_MEDIA_PRESENT") {
                end(error?.message)
                return
            }
            val updated =
                when (status) {
                    "PAUSED_PLAYBACK" -> active.copy(paused = true)
                    "PLAYING" -> active.copy(paused = false)
                    else -> active
                }
            confirmed.value = observed.copy(active = updated, receiverError = error?.message)
        }
    }

    fun end(error: String?) {
        sessionRevision++
        confirmed.value = CastPlaybackState(null, false, null, error)
    }

    fun forgetDevice() {
        if (!confirmed.value.pending) end(null)
    }

    private fun submit(
        next: RemotePlayback?,
        send: ((String?) -> Unit) -> Unit,
    ) {
        val previous = confirmed.value
        if (previous.pending) return
        val pending = previous.copy(pending = true, commandError = null, receiverError = null)
        confirmed.value = pending
        send { error ->
            if (confirmed.value === pending) {
                confirmed.value = CastPlaybackState(if (error == null) next else previous.active, false, error, null)
            }
        }
    }
}
