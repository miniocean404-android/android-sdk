package com.miniocean404.sdk.player.exo

import android.content.Context
import android.view.Surface
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.miniocean404.sdk.player.api.PlayerEngine
import com.miniocean404.sdk.player.api.PlayerEngineFactory
import com.miniocean404.sdk.player.api.PlayerEngineType
import com.miniocean404.sdk.player.api.PlayerSource
import com.miniocean404.sdk.player.api.PlayerState
import kotlin.math.roundToInt

public object ExoPlayerFactory : PlayerEngineFactory {
    override val type: PlayerEngineType = PlayerEngineType.EXO

    override fun create(
        context: Context,
        onChanged: () -> Unit,
    ): PlayerEngine = ExoEngine(context, onChanged)
}

private class ExoEngine(
    context: Context,
    onChanged: () -> Unit,
) : PlayerEngine {
    private val http = DefaultHttpDataSource.Factory()
    private val player =
        ExoPlayer
            .Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
            .build()
            .apply {
                addListener(
                    object : Player.Listener {
                        override fun onEvents(
                            player: Player,
                            events: Player.Events,
                        ) = onChanged()
                    },
                )
            }

    override val state: PlayerState
        get() {
            val size = player.videoSize
            val ended = player.playbackState == Player.STATE_ENDED
            return PlayerState(
                engine = PlayerEngineType.EXO,
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = player.duration.coerceAtLeast(0),
                speed = player.playbackParameters.speed,
                playWhenReady = player.playWhenReady && !ended,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                ended = ended,
                error = player.playerError,
                videoWidth = (size.width * size.pixelWidthHeightRatio).roundToInt(),
                videoHeight = size.height,
            )
        }

    override fun prepare(
        source: PlayerSource,
        initial: PlayerState,
    ) {
        http.setDefaultRequestProperties(source.headers)
        player.setMediaItem(MediaItem.fromUri(source.uri), initial.positionMs)
        player.setPlaybackSpeed(initial.speed)
        player.playWhenReady = initial.playWhenReady
        player.prepare()
    }

    override fun setSurface(surface: Surface?) = player.setVideoSurface(surface)

    override fun setPlayWhenReady(play: Boolean) {
        player.playWhenReady = play
    }

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    override fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)

    override fun release() = player.release()
}
