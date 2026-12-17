package com.miniocean404.sdk.player.ijk

import android.content.Context
import android.net.Uri
import android.view.Surface
import com.miniocean404.sdk.player.api.PlayerEngine
import com.miniocean404.sdk.player.api.PlayerEngineFactory
import com.miniocean404.sdk.player.api.PlayerEngineType
import com.miniocean404.sdk.player.api.PlayerSource
import com.miniocean404.sdk.player.api.PlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tv.danmaku.ijk.media.player.IMediaPlayer
import tv.danmaku.ijk.media.player.IjkMediaPlayer
import java.io.IOException
import kotlin.math.roundToInt

public object IjkPlayerFactory : PlayerEngineFactory {
    override val type: PlayerEngineType = PlayerEngineType.IJK

    override fun create(
        context: Context,
        onChanged: () -> Unit,
    ): PlayerEngine = IjkEngine(context, onChanged)
}

private class IjkEngine(
    private val context: Context,
    private val onChanged: () -> Unit,
) : PlayerEngine {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var player: IjkMediaPlayer? = null
    private var surface: Surface? = null
    private var released = false
    private var prepared = false
    private var seeking = false
    private var current = PlayerState(PlayerEngineType.IJK)

    override val state: PlayerState
        get() {
            if (prepared && !seeking && !current.ended && current.error == null) {
                current = current.copy(positionMs = checkNotNull(player).currentPosition.coerceAtLeast(0))
            }
            return current
        }

    override fun prepare(
        source: PlayerSource,
        initial: PlayerState,
    ) {
        current = initial
        scope.launch {
            var pending: IjkMediaPlayer? = null
            try {
                withContext(Dispatchers.IO) {
                    val native = IjkMediaPlayer()
                    pending = native
                    native.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "start-on-prepared", 0L)
                    // 切换内核时需要从上一个关键帧解码到目标时间。
                    native.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "enable-accurate-seek", 1L)
                    native.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "soundtouch", 1L)
                    val uri = Uri.parse(source.uri)
                    if (uri.scheme == "content") {
                        val file =
                            context.contentResolver.openFileDescriptor(uri, "r")
                                ?: throw IOException("Content provider did not return a file descriptor")
                        file.use { native.setDataSource(it.fileDescriptor) }
                    } else if (uri.scheme == "file") {
                        native.setDataSource(requireNotNull(uri.path) { "Missing local media path" })
                    } else {
                        native.setDataSource(source.uri, source.headers)
                    }
                }
                if (released) return@launch
                val native = checkNotNull(pending)
                listen(native)
                native.setSurface(surface)
                native.prepareAsync()
                player = native
                pending = null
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
                pending?.let { abandoned -> withContext(Dispatchers.IO) { abandoned.release() } }
            }
        }
    }

    private fun listen(native: IjkMediaPlayer) {
        native.setOnPreparedListener {
            prepared = true
            current = current.copy(durationMs = native.duration.coerceAtLeast(0), isBuffering = false)
            native.setSpeed(current.speed)
            if (current.positionMs > 0 && current.durationMs > 0) seekTo(current.positionMs)
            setPlayWhenReady(current.playWhenReady)
            onChanged()
        }
        native.setOnVideoSizeChangedListener { _, width, height, sarNum, sarDen ->
            val ratio = if (sarNum > 0 && sarDen > 0) sarNum.toFloat() / sarDen else 1f
            current = current.copy(videoWidth = (width * ratio).roundToInt(), videoHeight = height)
            onChanged()
        }
        native.setOnInfoListener { _, what, _ ->
            when (what) {
                IMediaPlayer.MEDIA_INFO_BUFFERING_START -> updateBuffering(true)
                IMediaPlayer.MEDIA_INFO_BUFFERING_END -> updateBuffering(false)
            }
            false
        }
        native.setOnSeekCompleteListener {
            seeking = false
            onChanged()
        }
        native.setOnCompletionListener {
            current =
                current.copy(isPlaying = false, playWhenReady = false, isBuffering = false, ended = true, positionMs = current.durationMs)
            onChanged()
        }
        native.setOnErrorListener { _, what, extra ->
            fail(IOException("IJK playback failed (what=$what, extra=$extra)"))
            true
        }
    }

    private fun updateBuffering(buffering: Boolean) {
        if (!prepared || current.ended || current.error != null) return
        current = current.copy(isBuffering = buffering, isPlaying = !buffering && current.playWhenReady)
        onChanged()
    }

    private fun fail(error: Throwable) {
        if (released) return
        prepared = false
        current = current.copy(isPlaying = false, isBuffering = false, error = error)
        onChanged()
    }

    override fun setSurface(surface: Surface?) {
        this.surface = surface
        player?.setSurface(surface)
    }

    override fun setPlayWhenReady(play: Boolean) {
        current = current.copy(playWhenReady = play, isPlaying = prepared && play && !current.isBuffering)
        if (prepared) {
            if (play) player?.start() else player?.pause()
        }
    }

    override fun seekTo(positionMs: Long) {
        current = current.copy(positionMs = positionMs, ended = false)
        if (prepared) {
            seeking = true
            player?.seekTo(positionMs)
        }
    }

    override fun setSpeed(speed: Float) {
        current = current.copy(speed = speed)
        if (prepared) player?.setSpeed(speed)
    }

    override fun release() {
        released = true
        surface = null
        val native = player ?: return
        native.resetListeners()
        native.setSurface(null)
        if (prepared) native.pause()
        player = null
        scope.launch(Dispatchers.IO) { native.release() }
    }
}
