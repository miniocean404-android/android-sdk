package com.miniocean404.sdk.player

import android.os.Handler
import android.os.Looper
import com.miniocean404.sdk.player.MyVideoView
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.state.PlayState

internal class PlaybackProgressSampler(
    private val host: Host,
) {
    internal interface Host {
        fun playerView(): MyVideoView?

        fun playbackController(): PlaybackController

        fun isLive(): Boolean
    }

    private val main = Handler(Looper.getMainLooper())

    private var ticking = false

    private val tickRunnable =
        object : Runnable {
            override fun run() {
                ticking = false
                val view = host.playerView() ?: return
                if (!ProgressSampling.keepsTicking(view.playState, host.isLive())) return
                sample()
                scheduleTick()
            }
        }

    fun onPlayStateChanged(state: PlayState) {
        if (host.isLive()) {
            stop()
            return
        }
        when (state) {
            PlayState.PLAYING -> {
                sample()
                scheduleTick()
            }

            PlayState.BUFFERING, PlayState.BUFFERED -> {
                scheduleTick()
            }

            PlayState.PAUSED, PlayState.IDLE -> {
                stop()
                flush()
            }

            PlayState.COMPLETED -> {
                stop()
                markFinished()
            }

            PlayState.PREPARING, PlayState.PREPARED, PlayState.ERROR, PlayState.START_ABORT -> {
                stop()
            }
        }
    }

    fun onSinkSave(
        progressKey: String?,
        positionMs: Long,
    ) {
        val view = host.playerView() ?: return
        val controller = host.playbackController()
        if (ProgressSampling.switchInFlight(controller.startedProgressKey(), controller.progressKey())) {
            PlayerLog.i("echo-progress sink skipped: content switch in flight key=" + progressKey)
            return
        }
        val duration = view.duration.coerceAtLeast(0L)
        PlayerGateways.progress().save(controller.progressOwner(), progressKey, positionMs, duration)
        if (positionMs <= 0 || progressKey != controller.progressKey() || !controller.isSamplingCurrentContent()) return
        if (duration <= 0) return
        PlayerGateways.progress().flushHistory(controller.vod(), positionMs.toInt(), duration.toInt())
    }

    fun stop() {
        main.removeCallbacks(tickRunnable)
        ticking = false
    }

    fun flushNow() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { flushNow() }
            return
        }
        stop()
        flush()
    }

    private fun scheduleTick() {
        if (ticking) return
        ticking = true
        main.postDelayed(tickRunnable, SAMPLE_INTERVAL_MS)
    }

    private fun sample() {
        val view = host.playerView() ?: return
        val controller = host.playbackController()
        val ready =
            ProgressSampling.shouldWrite(
                view.playState,
                view.isPlaying,
                host.isLive(),
                controller.isSamplingCurrentContent(),
            )
        if (!ready) return
        val duration = view.duration
        val position = view.currentPosition
        if (position <= 0) return
        PlayerGateways.progress().save(controller.progressOwner(), controller.progressKey(), position, duration)
        PlayerGateways.progress().onProgress(controller.vod(), position.toInt(), duration.toInt())
        PlayerLog.i("echo-progress sample: pos=" + position + " dur=" + duration + " key=" + controller.progressKey())
    }

    private fun flush() {
        val view = host.playerView() ?: return
        val controller = host.playbackController()
        if (host.isLive() || !controller.isSamplingCurrentContent()) return
        val duration = view.duration
        val position = view.currentPosition
        if (position <= 0) return
        val saved = PlayerGateways.progress().save(controller.progressOwner(), controller.progressKey(), position, duration)
        val written = PlayerGateways.progress().flushHistory(controller.vod(), position.toInt(), duration.toInt())
        if (saved) touchHistory(controller)
        PlayerLog.i(
            "echo-progress flush: pos=" + position + " dur=" + duration +
                " written=" + written + " history=" + saved + " key=" + controller.progressKey(),
        )
    }

    private fun markFinished() {
        val controller = host.playbackController()
        if (ProgressSampling.switchInFlight(controller.startedProgressKey(), controller.progressKey())) {
            PlayerLog.i("echo-progress finished skipped: content switch in flight")
            return
        }
        PlayerGateways.progress().markFinished(controller.vod())
        if (PlayerGateways.progress().canRecord(controller.progressKey())) touchHistory(controller)
        PlayerLog.i("echo-progress finished: key=" + controller.progressKey())
    }

    private fun touchHistory(controller: PlaybackController) {
        PlayerGateways.progress().touchHistory(controller.sourceKey(), controller.vod())
    }

    private fun PlaybackController.isSamplingCurrentContent(): Boolean {
        val started = startedPlaybackKey() ?: return false
        return isSameStartedContent() && currentSession()?.playbackKey() == started
    }

    internal companion object {
        private const val SAMPLE_INTERVAL_MS = 5_000L
    }
}

internal object ProgressSampling {
    fun keepsTicking(
        state: PlayState,
        live: Boolean,
    ): Boolean {
        if (live) return false
        return state == PlayState.PLAYING || state == PlayState.BUFFERING || state == PlayState.BUFFERED
    }

    fun switchInFlight(
        startedKey: String?,
        progressKey: String?,
    ): Boolean {
        if (startedKey == null || progressKey == null) return false
        return startedKey != progressKey
    }

    fun sameContentRestart(
        startedPlaybackKey: String?,
        currentPlaybackKey: String?,
    ): Boolean {
        if (startedPlaybackKey.isNullOrEmpty() || currentPlaybackKey.isNullOrEmpty()) return false
        return startedPlaybackKey == currentPlaybackKey
    }

    fun restartKeepsProgress(
        userPickedLine: Boolean,
        startedPlaybackKey: String?,
        currentPlaybackKey: String?,
        refreshKeepsProgress: Boolean = false,
    ): Boolean = refreshKeepsProgress || userPickedLine || sameContentRestart(startedPlaybackKey, currentPlaybackKey)

    fun lineSwitchMigrate(
        userPickedLine: Boolean,
        startedKey: String?,
        targetKey: String?,
        position: Long,
    ): Boolean {
        if (!userPickedLine) return false
        if (startedKey.isNullOrEmpty() || targetKey.isNullOrEmpty()) return false
        if (startedKey == targetKey) return false
        return position > 0
    }

    fun shouldWrite(
        state: PlayState,
        playing: Boolean,
        live: Boolean,
        sameContent: Boolean,
    ): Boolean {
        if (live || !playing || !sameContent) return false
        return state == PlayState.PLAYING
    }
}
