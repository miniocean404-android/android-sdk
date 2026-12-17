package com.miniocean404.sdk.player.system

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import com.miniocean404.sdk.player.api.PlayerEngine
import com.miniocean404.sdk.player.api.PlayerEngineFactory
import com.miniocean404.sdk.player.api.PlayerEngineType
import com.miniocean404.sdk.player.api.PlayerSource
import com.miniocean404.sdk.player.api.PlayerState
import java.io.IOException

public object SystemPlayerFactory : PlayerEngineFactory {
    override val type: PlayerEngineType = PlayerEngineType.SYSTEM

    override fun create(
        context: Context,
        onChanged: () -> Unit,
    ): PlayerEngine = SystemEngine(context, onChanged)
}

private class SystemEngine(
    private val context: Context,
    private val onChanged: () -> Unit,
) : PlayerEngine {
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("SystemPlayer").apply { start() }
    private val worker = Handler(thread.looper)
    private var player: MediaPlayer? = null
    private var current = PlayerState(PlayerEngineType.SYSTEM)
    private var surface: Surface? = null
    private var prepared = false
    private var started = false
    private var appliedSpeed = 1f
    private var seeking: Long? = null
    private var released = false

    @Volatile
    private var position = 0L

    override val state: PlayerState
        get() =
            if (prepared && seeking == null && !current.ended && current.error == null) {
                current.copy(positionMs = position)
            } else {
                current
            }

    override fun prepare(
        source: PlayerSource,
        initial: PlayerState,
    ) {
        current = initial
        val output = surface
        worker.post {
            execute {
                val native = MediaPlayer()
                player = native
                listen(native)
                native.setDataSource(context, Uri.parse(source.uri), source.headers)
                if (output?.isValid == true) native.setSurface(output)
                native.prepareAsync()
            }
        }
    }

    private fun listen(native: MediaPlayer) {
        native.setOnPreparedListener {
            execute {
                val duration = native.duration.toLong().coerceAtLeast(0)
                publish {
                    prepared = true
                    val resume = current.positionMs > 0 && duration > 0
                    current = current.copy(durationMs = duration, isBuffering = resume)
                    setSurface(surface)
                    if (resume) {
                        seekTo(current.positionMs.coerceAtMost(duration))
                    } else {
                        setPlayWhenReady(current.playWhenReady)
                    }
                }
            }
        }
        native.setOnVideoSizeChangedListener { _, width, height ->
            publish { current = current.copy(videoWidth = width, videoHeight = height) }
        }
        native.setOnInfoListener { _, what, _ ->
            if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START || what == MediaPlayer.MEDIA_INFO_BUFFERING_END) {
                publish {
                    if (!prepared || current.ended) return@publish
                    val buffering = what == MediaPlayer.MEDIA_INFO_BUFFERING_START
                    current = current.copy(isBuffering = buffering, isPlaying = started && !buffering)
                }
            }
            false
        }
        native.setOnSeekCompleteListener {
            execute {
                position = native.currentPosition.toLong().coerceAtLeast(0)
                publish {
                    val target = seeking ?: return@publish
                    seeking = null
                    if (target != current.positionMs) {
                        seekTo(current.positionMs)
                    } else {
                        if (!started) current = current.copy(isBuffering = false)
                        setPlayWhenReady(current.playWhenReady)
                    }
                }
            }
        }
        native.setOnCompletionListener {
            worker.removeCallbacks(sample)
            publish {
                started = false
                seeking = null
                current =
                    current.copy(
                        positionMs = current.durationMs,
                        playWhenReady = false,
                        isPlaying = false,
                        isBuffering = false,
                        ended = true,
                    )
            }
        }
        native.setOnErrorListener { _, what, extra ->
            fail(IOException("MediaPlayer playback failed (what=$what, extra=$extra)"))
            true
        }
    }

    override fun setSurface(surface: Surface?) {
        this.surface = surface
        if (prepared) command { setSurface(surface?.takeIf { it.isValid }) }
    }

    override fun setPlayWhenReady(play: Boolean) {
        current = current.copy(playWhenReady = play)
        if (!prepared || play == started || (play && seeking != null)) return
        started = play
        current = current.copy(isPlaying = play && !current.isBuffering)
        command {
            if (play) {
                start()
                worker.post(sample)
            } else {
                worker.removeCallbacks(sample)
                pause()
                position = currentPosition.toLong().coerceAtLeast(0)
                publish {}
            }
        }
        if (play) setSpeed(current.speed)
    }

    override fun setSpeed(speed: Float) {
        current = current.copy(speed = speed)
        // 系统在设置非零倍速时会自动开始播放。
        if (started && appliedSpeed != speed) {
            appliedSpeed = speed
            command { playbackParams = playbackParams.setSpeed(speed) }
        }
    }

    override fun seekTo(positionMs: Long) {
        current = current.copy(positionMs = positionMs, ended = false)
        if (!prepared || seeking != null) return
        seeking = positionMs
        command {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                seekTo(positionMs, MediaPlayer.SEEK_CLOSEST)
            } else {
                seekTo(positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
        }
    }

    private val sample =
        object : Runnable {
            override fun run() {
                execute {
                    val native = player ?: return@execute
                    position = native.currentPosition.toLong().coerceAtLeast(0)
                    worker.postDelayed(this, 125)
                }
            }
        }

    private fun command(action: MediaPlayer.() -> Unit) {
        worker.post { execute { player?.action() } }
    }

    private fun execute(action: () -> Unit) {
        try {
            action()
        } catch (error: IOException) {
            fail(error)
        } catch (error: SecurityException) {
            fail(error)
        } catch (error: IllegalArgumentException) {
            fail(error)
        } catch (error: IllegalStateException) {
            fail(error)
        }
    }

    private fun fail(error: Throwable) {
        dispose()
        publish {
            current = state.copy(isPlaying = false, isBuffering = false, error = error)
            prepared = false
            started = false
        }
    }

    private fun publish(update: () -> Unit) {
        main.post {
            if (!released && current.error == null) {
                update()
                onChanged()
            }
        }
    }

    override fun release() {
        if (released) return
        released = true
        surface = null
        if (current.error == null) worker.postAtFrontOfQueue { dispose() }
    }

    private fun dispose() {
        thread.quit()
        player?.release()
        player = null
    }
}
