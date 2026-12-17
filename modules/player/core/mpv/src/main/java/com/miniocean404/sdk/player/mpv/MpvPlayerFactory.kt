package com.miniocean404.sdk.player.mpv

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.Surface
import com.miniocean404.sdk.player.api.PlayerEngine
import com.miniocean404.sdk.player.api.PlayerEngineFactory
import com.miniocean404.sdk.player.api.PlayerEngineType
import com.miniocean404.sdk.player.api.PlayerSource
import com.miniocean404.sdk.player.api.PlayerState
import `is`.xyz.mpv.MPV
import `is`.xyz.mpv.MPV.mpvEvent
import `is`.xyz.mpv.MPVNode
import `is`.xyz.mpv.propFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToLong

public object MpvPlayerFactory : PlayerEngineFactory {
    override val type: PlayerEngineType = PlayerEngineType.MPV

    override fun create(
        context: Context,
        onChanged: () -> Unit,
    ): PlayerEngine = MpvEngine(context, onChanged)
}

private class MpvEngine(
    private val context: Context,
    private val onChanged: () -> Unit,
) : PlayerEngine {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var events: Job? = null
    private var player: MPV? = null
    private var descriptor: ParcelFileDescriptor? = null
    private var surface: Surface? = null
    private var size: String? = null
    private var released = false
    private var loaded = false

    // 首帧或跳转尚未完成时，time-pos 可能仍是上一次的位置。
    private var awaitingRestart = true
    private var current = PlayerState(PlayerEngineType.MPV)

    override val state: PlayerState
        get() {
            if (loaded && !awaitingRestart && !current.ended && current.error == null) {
                player?.getPropertyDouble("time-pos")?.let {
                    current = current.copy(positionMs = it.milliseconds())
                }
            }
            return current
        }

    override fun prepare(
        source: PlayerSource,
        initial: PlayerState,
    ) {
        current = initial
        scope.launch {
            var pending: MPV? = null
            var file: ParcelFileDescriptor? = null
            try {
                val path =
                    withContext(Dispatchers.IO) {
                        val uri = Uri.parse(source.uri)
                        val media =
                            when (uri.scheme) {
                                "content" -> {
                                    val fd =
                                        context.contentResolver.openFileDescriptor(uri, "r")
                                            ?: throw IOException("Content provider returned no descriptor")
                                    file = fd
                                    "fd://${fd.fd}"
                                }

                                "file" -> {
                                    requireNotNull(uri.path) { "Missing local media path" }
                                }

                                else -> {
                                    source.uri
                                }
                            }
                        val native = MPV(context)
                        pending = native
                        native.configure(source)
                        media
                    }
                if (released) return@launch
                val native = checkNotNull(pending)
                player = native
                descriptor = file
                file = null
                pending = null
                listen(native, current.positionMs)
                surface?.let { attach(native, it) }
                setSpeed(current.speed)
                if (current.positionMs > 0) {
                    runCommand("start") { setOptionString("start", (current.positionMs / 1000.0).toString()) }
                }
                runCommand("loadfile") { command("loadfile", path) }
                setPlayWhenReady(current.playWhenReady)
            } catch (error: IOException) {
                fail(error)
            } catch (error: SecurityException) {
                fail(error)
            } catch (error: IllegalArgumentException) {
                fail(error)
            } catch (error: IllegalStateException) {
                fail(error)
            } catch (error: LinkageError) {
                fail(error)
            } finally {
                if (pending != null || file != null) withContext(Dispatchers.IO) { file.use { pending?.close() } }
            }
        }
    }

    private fun MPV.configure(source: PlayerSource) {
        check(isInitialized) { "MPV initialization failed" }

        fun option(
            name: String,
            value: String,
        ) {
            val code = setOptionString(name, value)
            if (code < 0) throw IOException("MPV option $name failed: ${errorString(code)}")
        }
        option("msg-level", "all=no")
        option("vo", "null")
        option("gpu-context", "android")
        option("hwdec", "mediacodec-copy")
        if (source.uri.startsWith("https:", ignoreCase = true)) {
            val cert = File(context.cacheDir, "mpv-ca-0.1.1.pem")
            if (!cert.isFile) {
                val temp = File.createTempFile("mpv-ca", ".pem", context.cacheDir)
                try {
                    context.assets.open("cacert.pem").use { input -> temp.outputStream().use { input.copyTo(it) } }
                    if (!temp.renameTo(cert)) throw IOException("Cannot install MPV CA bundle")
                } finally {
                    if (temp.exists()) temp.delete()
                }
            }
            option("tls-ca-file", cert.path)
            option("tls-verify", "yes")
        }
        if (source.headers.isNotEmpty()) {
            val code = setPropertyNode("http-header-fields", headerFields(source.headers))
            if (code < 0) throw IOException("MPV HTTP headers failed: ${errorString(code)}")
        }
    }

    private fun listen(
        native: MPV,
        startPositionMs: Long,
    ) {
        // eventFlow 不重放，必须在 loadfile 前完成订阅。
        events =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                val cachePause = native.propFlow<Boolean>("paused-for-cache", false)
                launch {
                    cachePause.collect { buffering ->
                        if (!awaitingRestart && current.error == null && !current.ended) {
                            current = current.copy(isBuffering = buffering, isPlaying = current.playWhenReady && !buffering)
                            onChanged()
                        }
                    }
                }
                native.eventFlow.collect { (event, data) ->
                    if (current.error != null || current.ended) return@collect
                    when (event) {
                        mpvEvent.MPV_EVENT_FILE_LOADED -> {
                            loaded = true
                            current = current.copy(durationMs = native.getPropertyDouble("duration")?.milliseconds() ?: 0)
                            if (current.positionMs != startPositionMs) seekTo(current.positionMs)
                        }

                        mpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                            if (!loaded || native.getPropertyBoolean("seeking") == true) return@collect
                            awaitingRestart = false
                            current = current.copy(isBuffering = cachePause.value, isPlaying = current.playWhenReady && !cachePause.value)
                        }

                        mpvEvent.MPV_EVENT_VIDEO_RECONFIG -> {
                            current =
                                current.copy(
                                    videoWidth = native.getPropertyInt("dwidth") ?: 0,
                                    videoHeight = native.getPropertyInt("dheight") ?: 0,
                                )
                        }

                        mpvEvent.MPV_EVENT_END_FILE -> {
                            current = current.endFile(data)
                        }

                        else -> {
                            return@collect
                        }
                    }
                    onChanged()
                }
            }
    }

    private fun runCommand(
        operation: String,
        call: MPV.() -> Int,
    ) {
        val native = player ?: return
        if (current.error != null) return
        val code = native.call()
        if (code < 0) fail(IOException("MPV $operation failed: ${native.errorString(code)}"))
    }

    private fun fail(error: Throwable) {
        if (released) return
        current = current.copy(isPlaying = false, isBuffering = false, error = error)
        onChanged()
    }

    override fun setSurface(surface: Surface?) {
        if (this.surface === surface) return
        val old = this.surface
        this.surface = surface
        size = null
        val native = player ?: return
        if (old != null) {
            native.setPropertyString("vo", "null")
            native.setPropertyString("force-window", "no")
            native.detachSurface()
        }
        if (surface != null) attach(native, surface)
    }

    private fun attach(
        native: MPV,
        output: Surface,
    ) {
        native.attachSurface(output)
        size?.let { native.setPropertyString("android-surface-size", it) }
        runCommand("force-window") { setOptionString("force-window", "yes") }
        runCommand("vo") { setPropertyString("vo", "gpu") }
    }

    override fun setSurfaceSize(
        width: Int,
        height: Int,
    ) {
        if (width <= 0 || height <= 0) return
        val dimensions = "${width}x$height"
        size = dimensions
        runCommand("android-surface-size") { setPropertyString("android-surface-size", dimensions) }
    }

    override fun setPlayWhenReady(play: Boolean) {
        current = current.copy(playWhenReady = play, isPlaying = loaded && play && !current.isBuffering && current.error == null)
        runCommand("pause") { setPropertyBoolean("pause", !play) }
    }

    override fun seekTo(positionMs: Long) {
        current = current.copy(positionMs = positionMs, ended = false)
        awaitingRestart = true
        if (loaded) runCommand("seek") { command("seek", (positionMs / 1000.0).toString(), "absolute+exact") }
    }

    override fun setSpeed(speed: Float) {
        current = current.copy(speed = speed)
        runCommand("speed") { setPropertyDouble("speed", speed.toDouble()) }
    }

    override fun release() {
        released = true
        events?.cancel()
        val attached = surface != null
        surface = null
        val native = player ?: return
        player = null
        val file = descriptor
        descriptor = null
        // 切换时可能仍有帧在等待 GPU，不能在主线程同步重配 vo。
        scope.launch(Dispatchers.IO) {
            file.use {
                try {
                    native.setPropertyBoolean("pause", true)
                    if (attached) native.detachSurface()
                } finally {
                    native.close()
                }
            }
        }
    }
}

private fun Double.milliseconds(): Long = (this * 1000).roundToLong().coerceAtLeast(0)

internal fun headerFields(headers: Map<String, String>): MPVNode.ArrayNode =
    MPVNode.ArrayNode(headers.map { (name, value) -> MPVNode.StringNode("$name: $value") }.toTypedArray())

internal fun PlayerState.endFile(data: MPVNode): PlayerState =
    when (val reason = data["reason"]?.asString()) {
        "eof" -> {
            copy(positionMs = durationMs, isPlaying = false, isBuffering = false, ended = true, playWhenReady = false)
        }

        "redirect", "stop", "quit" -> {
            this
        }

        else -> {
            copy(
                isPlaying = false,
                isBuffering = false,
                error = IOException("MPV playback failed: ${data["file_error"]?.asString() ?: reason}"),
            )
        }
    }
