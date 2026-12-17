package com.miniocean404.sdk.editor.ui

import android.net.Uri
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

internal class EditorPlayback(
    val player: ExoPlayer,
) : Player.Listener {
    var duration by mutableStateOf(0L)
    var size by mutableStateOf(IntSize.Zero)
    var error by mutableStateOf<String?>(null)

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        size = IntSize(videoSize.width, videoSize.height)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) duration = player.duration.coerceAtLeast(0)
    }

    override fun onPlayerError(error: PlaybackException) {
        this.error = "播放失败（${error.errorCodeName}），请检查素材和网络连接"
    }
}

@Composable
internal fun rememberPlayback(
    uri: Uri?,
    play: Boolean,
    cut: Cut,
    volume: Float,
): EditorPlayback? {
    if (uri == null) return null
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val playback = remember(context, uri) { EditorPlayback(ExoPlayer.Builder(context).build()) }
    val player = playback.player
    val range by rememberUpdatedState(cut)
    DisposableEffect(player) {
        player.addListener(playback)
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        onDispose {
            player.removeListener(playback)
            player.release()
        }
    }
    LaunchedEffect(player, volume) { player.volume = volume }
    LaunchedEffect(player, cut.start) { player.seekTo(cut.start) }
    LaunchedEffect(player, play, lifecycle) {
        if (play) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    player.play()
                    while (true) {
                        if (player.playbackState == Player.STATE_ENDED || player.currentPosition >= (range.end ?: Long.MAX_VALUE)) {
                            player.seekTo(range.start)
                        }
                        delay(40)
                    }
                } finally {
                    player.pause()
                }
            }
        } else {
            player.pause()
        }
    }
    return playback
}

@Composable
internal fun VideoPreview(
    playback: EditorPlayback,
    modifier: Modifier,
) {
    AndroidView(
        factory = { context -> TextureView(context) },
        modifier = modifier,
        onReset = null,
        update = { playback.player.setVideoTextureView(it) },
        onRelease = { playback.player.clearVideoTextureView(it) },
    )
}
