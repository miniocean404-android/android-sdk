package com.miniocean404.sdk.player.vlc

import android.content.Context
import android.net.Uri
import android.view.Surface
import com.miniocean404.sdk.player.api.PlayerEngine
import com.miniocean404.sdk.player.api.PlayerEngineFactory
import com.miniocean404.sdk.player.api.PlayerEngineType
import com.miniocean404.sdk.player.api.PlayerSource
import com.miniocean404.sdk.player.api.PlayerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.MediaPlayer.Event
import java.io.IOException
import kotlin.math.roundToInt

public object VlcPlayerFactory : PlayerEngineFactory {
    override val type: PlayerEngineType = PlayerEngineType.VLC

    override fun create(
        context: Context,
        onChanged: () -> Unit,
    ): PlayerEngine = VlcEngine(context, onChanged)
}

private class VlcEngine(
    private val context: Context,
    private val onChanged: () -> Unit,
) : PlayerEngine {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var windowWidth = 0
    private var windowHeight = 0
    private var ready = false
    private var pendingSeek: Long? = null

    override var state = PlayerState(PlayerEngineType.VLC)
        private set

    override fun prepare(
        source: PlayerSource,
        initial: PlayerState,
    ) {
        state = initial
        scope.launch {
            try {
                withContext(Dispatchers.IO) { open(source) }
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            }
        }
    }

    private suspend fun open(source: PlayerSource) {
        val uri = Uri.parse(source.uri)
        val file =
            if (uri.scheme == "content") {
                context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IOException("Content provider did not return a file descriptor")
            } else {
                null
            }
        // libVLC 借用描述符，停止播放后才能关闭。
        file.use {
            // 长 GOP 续播需要从关键帧解码，跳过中间的参考帧会产生灰块。
            val vlc = LibVLC(context, arrayListOf("--no-avcodec-hurry-up", "--avcodec-threads=1"))
            try {
                val media =
                    when {
                        file != null -> Media(vlc, file.fileDescriptor)
                        uri.scheme == null -> Media(vlc, source.uri)
                        else -> Media(vlc, uri)
                    }
                try {
                    source.headers.forEach { (name, value) ->
                        when (name.lowercase()) {
                            "user-agent" -> media.addOption(":http-user-agent=$value")
                            "referer" -> media.addOption(":http-referrer=$value")
                            else -> throw IllegalArgumentException("VLC only supports User-Agent and Referer headers")
                        }
                    }
                    play(vlc, media)
                } finally {
                    media.release()
                }
            } finally {
                vlc.release()
            }
        }
    }

    private suspend fun play(
        vlc: LibVLC,
        media: Media,
    ) {
        val native = MediaPlayer(vlc)
        try {
            withContext(Dispatchers.Main.immediate) {
                // 单 Surface 不提供独立字幕层，使用 VLC 软件解码避免硬解回读时色彩错位。
                media.setHWDecoderEnabled(false, false)
                if (state.positionMs > 0) media.addOption(":start-time=${state.positionMs / 1000.0}")
                if (!state.playWhenReady) media.addOption(":start-paused")
                pendingSeek = null
                native.media = media
                native.setEventListener(::onEvent)
                player = native
                try {
                    setSurface(surface)
                    native.play()
                    awaitCancellation()
                } finally {
                    native.setEventListener(null)
                    native.getVLCVout().detachViews()
                    player = null
                }
            }
        } finally {
            native.stop()
            native.release()
        }
    }

    private fun onEvent(event: Event) {
        val native = player ?: return
        if (state.error != null || state.ended) return
        when (event.type) {
            Event.Playing, Event.Paused -> {
                ready = true
                val playing = event.type == Event.Playing
                state =
                    state.copy(
                        isBuffering = false,
                        isPlaying = playing && state.playWhenReady,
                        durationMs = maxOf(state.durationMs, native.length),
                    )
                applySeek(native)
                if (playing && !state.playWhenReady && native.isPlaying) native.pause()
                if (!playing && state.playWhenReady) native.play()
            }

            Event.SeekableChanged -> {
                applySeek(native)
            }

            Event.Vout, Event.ESSelected -> {
                val track = native.currentVideoTrack ?: return
                val ratio = if (track.sarDen > 0 && track.sarNum > 0) track.sarNum.toFloat() / track.sarDen else 1f
                state = state.copy(videoWidth = (track.width * ratio).roundToInt(), videoHeight = track.height)
            }

            Event.LengthChanged -> {
                state = state.copy(durationMs = event.lengthChanged.coerceAtLeast(0))
            }

            Event.TimeChanged -> {
                if (pendingSeek != null || !state.playWhenReady) return
                if (native.rate != state.speed) native.rate = state.speed
                state = state.copy(positionMs = event.timeChanged.coerceAtLeast(0))
            }

            Event.Buffering -> {
                val buffering = event.buffering < 100f && (state.playWhenReady || !ready)
                state = state.copy(isBuffering = buffering, isPlaying = !buffering && state.playWhenReady && native.isPlaying)
            }

            Event.EndReached -> {
                state =
                    state.copy(
                        isPlaying = false,
                        playWhenReady = false,
                        isBuffering = false,
                        ended = true,
                        positionMs = state.durationMs,
                    )
            }

            Event.EncounteredError -> {
                return fail(IOException("VLC playback failed"))
            }

            else -> {
                return
            }
        }
        onChanged()
    }

    private fun fail(error: Throwable) {
        state = state.copy(isPlaying = false, isBuffering = false, error = error)
        onChanged()
    }

    override fun setSurface(surface: Surface?) {
        this.surface = surface
        val output = player?.getVLCVout() ?: return
        output.detachViews()
        if (surface == null || !surface.isValid) return
        output.setVideoSurface(surface, null)
        setSurfaceSize(windowWidth, windowHeight)
        output.attachViews { _, _, _, width, height, sarNum, sarDen ->
            val ratio = if (sarNum > 0 && sarDen > 0) sarNum.toFloat() / sarDen else 1f
            state = state.copy(videoWidth = (width * ratio).roundToInt(), videoHeight = height)
            onChanged()
        }
    }

    override fun setSurfaceSize(
        width: Int,
        height: Int,
    ) {
        windowWidth = width
        windowHeight = height
        if (width > 0 && height > 0) player?.getVLCVout()?.setWindowSize(width, height)
    }

    override fun setPlayWhenReady(play: Boolean) {
        state = state.copy(playWhenReady = play, isPlaying = play && state.isPlaying)
        if (ready) {
            if (play) player?.play() else player?.pause()
        }
    }

    override fun seekTo(positionMs: Long) {
        pendingSeek = positionMs
        state = state.copy(positionMs = positionMs, ended = false)
        player?.let(::applySeek)
    }

    private fun applySeek(native: MediaPlayer) {
        val position = pendingSeek ?: return
        if (ready && native.isSeekable) {
            pendingSeek = null
            native.setTime(position, false)
        }
    }

    override fun setSpeed(speed: Float) {
        state = state.copy(speed = speed)
        player?.rate = speed
    }

    override fun release() {
        surface = null
        scope.cancel()
    }
}
