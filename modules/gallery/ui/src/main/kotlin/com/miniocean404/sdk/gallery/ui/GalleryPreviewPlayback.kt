package com.miniocean404.sdk.gallery.ui

import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import com.miniocean404.sdk.gallery.GalleryMedia
import com.miniocean404.sdk.gallery.openLiveVideo
import com.miniocean404.sdk.player.engine.PlayerEngine
import com.miniocean404.sdk.player.engine.PlayerEngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

@Composable
internal fun livePreviewUri(
    media: GalleryMedia,
    onError: (String) -> Unit,
): Uri? {
    val context = LocalContext.current
    var uri by remember(media.uri) { mutableStateOf<Uri?>(null) }
    LaunchedEffect(media.uri) {
        try {
            val video = openLiveVideo(context, media)
            if (video == null) {
                onError("未找到实况视频，请检查原文件")
            } else {
                try {
                    uri = video.uri
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable + Dispatchers.IO) { video.close() }
                }
            }
        } catch (_: SecurityException) {
            onError("无法访问实况视频，请重新授权")
        } catch (_: IOException) {
            onError("实况视频读写失败，请检查原文件和存储空间")
        }
    }
    return uri
}

@Composable
internal fun rememberPreviewPlayer(
    uri: Uri,
    live: Boolean,
    positions: MutableMap<Uri, Long>,
    onFrame: () -> Unit,
    onSize: (Size) -> Unit,
    onError: (String) -> Unit,
): Player? {
    val context = LocalContext.current
    var player by remember(uri) { mutableStateOf<Player?>(null) }
    DisposableEffect(uri) {
        val engine = PlayerEngine(context, PlayerEngineConfig(surfaceRender = false))
        val video: Player = checkNotNull(engine.player)
        val listener =
            object : Player.Listener {
                override fun onRenderedFirstFrame() = onFrame()

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        onSize(Size(videoSize.width * videoSize.pixelWidthHeightRatio, videoSize.height.toFloat()))
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    onError("视频播放失败（${error.errorCodeName}），请检查文件或权限")
                }
            }
        video.addListener(listener)
        engine.setDataSource(uri.toString(), null)
        if (engine.prepare()) {
            if (live) {
                video.repeatMode = Player.REPEAT_MODE_ONE
            } else {
                positions[uri]?.let { video.seekTo(it) }
            }
            player = video
        } else {
            onError("无法准备视频，请检查原文件")
        }
        onDispose {
            if (!live) positions[uri] = if (video.playbackState == Player.STATE_ENDED) 0 else video.currentPosition
            video.removeListener(listener)
            engine.release()
        }
    }
    player?.let { video ->
        var resume by remember(video) { mutableStateOf(live) }
        LifecycleStartEffect(video) {
            if (resume) video.play()
            onStopOrDispose {
                resume = video.playWhenReady
                video.pause()
            }
        }
    }
    return player
}

@Composable
internal fun PreviewVideo(
    player: Player,
    modifier: Modifier,
) {
    AndroidView(
        factory = { context -> TextureView(context).also(player::setVideoTextureView) },
        modifier = modifier,
        onRelease = { player.clearVideoTextureView(it) },
    )
}

@Composable
internal fun PreviewVideoControls(player: Player) {
    var playing by remember(player) { mutableStateOf(player.playWhenReady && player.playbackState != Player.STATE_ENDED) }
    var duration by remember(player) { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    var position by remember(player) { mutableLongStateOf(player.currentPosition) }
    var seeking by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener =
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
                    duration = player.duration.coerceAtLeast(0L)
                    if (!seeking) position = player.currentPosition
                }
            }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(playing, seeking) {
        while (playing && !seeking) {
            position = player.currentPosition
            delay(150)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = {
                if (playing) {
                    player.pause()
                } else {
                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                    player.play()
                }
            },
            modifier = Modifier.testTag("gallery_video_play"),
        ) {
            Icon(
                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                if (playing) "暂停" else "播放",
                Modifier.size(44.dp),
                tint = Color.White,
            )
        }
        Column {
            Text("${videoTime(position)} / ${videoTime(duration)}", color = Color.White, fontSize = 12.sp)
            val slider = remember(duration) { SliderState(trackRange = 0f..duration.coerceAtLeast(1L).toFloat()) }
            slider.value = position.toFloat()
            Slider(
                state = slider,
                onValueChange = {
                    seeking = true
                    position = it.toLong()
                },
                onValueChangeFinished = {
                    player.seekTo(position)
                    seeking = false
                },
                enabled = duration > 0L,
                modifier = Modifier.fillMaxWidth().height(24.dp).testTag("gallery_video_seek"),
                thumb = { Box(Modifier.size(9.dp).background(Color.White, CircleShape)) },
                track = {
                    Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.4f))) {
                        val fraction = position.toFloat() / duration.coerceAtLeast(1L)
                        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(Color.White))
                    }
                },
            )
        }
    }
}

private fun videoTime(ms: Long): String = String.format(Locale.ROOT, "%02d:%02d", ms / 60000, ms / 1000 % 60)
