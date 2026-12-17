package com.miniocean404.sdk.player.ui.portrait

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.api.PlayerState
import com.miniocean404.sdk.player.ui.common.playerTime
import com.miniocean404.sdk.player.ui.common.togglePlayback
import kotlin.math.abs

internal val Tangerine = Color(0xFFFF8B3E)

@Composable
internal fun PortraitOverlay(
    controller: PlayerController,
    state: PlayerState,
    title: String,
    episodes: List<String>,
    index: Int,
    onEpisode: (Int) -> Unit,
    onBack: () -> Unit,
    onShare: (() -> Unit)?,
    comments: PortraitComments?,
    social: PortraitSocial?,
    previewUri: Uri?,
    previewFrame: (suspend (Long) -> Bitmap?)?,
    short: Boolean,
    clean: Boolean,
    open: (Sheet) -> Unit,
) {
    val currentSocial by rememberUpdatedState(social)
    val onComments: (() -> Unit)? = if (comments != null) ({ open(Sheet.Comments) }) else social?.onComments
    val select by rememberUpdatedState(onEpisode)
    var seeking by remember(index) { mutableStateOf<Long?>(null) }
    var boost by remember { mutableStateOf(false) }
    var likeAt by remember { mutableStateOf<Offset?>(null) }
    Box(
        Modifier
            .fillMaxSize()
            .testTag("portrait.video")
            .semantics {
                onClick(if (state.playWhenReady) "暂停" else "播放") {
                    controller.togglePlayback()
                    true
                }
            }.pointerInput(controller, index, social != null) {
                var speed = 1f
                detectTapGestures(
                    onTap = { controller.togglePlayback() },
                    onDoubleTap =
                        if (social == null) {
                            null
                        } else {
                            { point ->
                                likeAt = point
                                currentSocial?.onLike(true)
                            }
                        },
                    onLongPress = {
                        speed = controller.state.value.speed
                        boost = true
                        controller.setSpeed(maxOf(2f, speed))
                    },
                    onPress = {
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (boost) {
                                controller.setSpeed(speed)
                                boost = false
                            }
                        }
                    },
                )
            }.pointerInput(controller, index, episodes.size) {
                var delta = Offset.Zero
                var base = 0L
                var horizontal: Boolean? = null
                detectDragGestures(
                    onDragStart = {
                        delta = Offset.Zero
                        horizontal = null
                        base = controller.state.value.positionMs
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        delta += amount
                        if (horizontal == null && delta != Offset.Zero) horizontal = abs(delta.x) > abs(delta.y)
                        val duration = controller.state.value.durationMs
                        if (horizontal == true && duration > 0) {
                            seeking = (base + (delta.x / size.width * minOf(duration, 120000L)).toLong()).coerceIn(0L, duration)
                        }
                    },
                    onDragEnd = {
                        seeking?.let(controller::seekTo)
                        seeking = null
                        if (horizontal == false && abs(delta.y) > 48.dp.toPx()) {
                            val next = index + if (delta.y < 0) 1 else -1
                            if (next in episodes.indices) select(next)
                        }
                    },
                    onDragCancel = { seeking = null },
                )
            },
    ) {
        if (!clean) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0x80000000), Color.Transparent)))
                    .statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onBack, Modifier.testTag("portrait.back")) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "返回", tint = Color.White)
                }
                val label = episodes.getOrNull(index).orEmpty()
                Text(
                    if (label.isBlank() || label.all(Char::isDigit)) "第${index + 1}集" else label,
                    Modifier.weight(1f),
                    color = Color.White,
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    Modifier.testTag("portrait.speed").clickable { open(Sheet.Speed) }.height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Speed, "倍速", Modifier.size(20.dp), Color.White)
                    Text(" ${state.speed}x", color = Color.White, fontSize = 14.sp)
                }
                IconButton({ open(Sheet.More) }, Modifier.testTag("portrait.more")) {
                    Icon(Icons.Rounded.MoreVert, "更多", tint = Color.White)
                }
            }
        }
        Box(Modifier.align(Alignment.Center)) {
            when {
                state.error != null -> {
                    Text(
                        "播放失败，点此重试",
                        Modifier.testTag("portrait.retry").clickable { controller.play() }.padding(16.dp),
                        color = Color.White,
                    )
                }

                state.isBuffering -> {
                    CircularProgressIndicator(color = Color.White)
                }

                !state.playWhenReady || state.ended -> {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(64.dp), Color.White)
                }
            }
        }
        if (boost) {
            Text(
                "${state.speed}x 快进中",
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 54.dp)
                    .background(Color(0x99000000), RoundedCornerShape(24.dp))
                    .padding(12.dp, 6.dp),
                color = Color.White,
            )
        }
        likeAt?.let { point ->
            val animation = remember(point) { Animatable(0f) }
            LaunchedEffect(point) {
                animation.animateTo(1f, tween(750))
                likeAt = null
            }
            Icon(
                Icons.Rounded.Favorite,
                null,
                Modifier.size(72.dp).graphicsLayer {
                    translationX = point.x - size.width / 2
                    translationY = point.y - size.height / 2 - animation.value * 100.dp.toPx()
                    alpha = ((1f - animation.value) * 1.5f).coerceAtMost(1f)
                    rotationZ = -15f
                },
                Tangerine,
            )
        }
        if (!clean && seeking == null) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))))
                    .padding(start = 16.dp, end = 68.dp, bottom = 48.dp),
            ) {
                if (!short && social?.onDanmaku != null) {
                    Text("弹", Modifier.testTag("portrait.danmaku").clickable(onClick = social.onDanmaku).padding(10.dp), Color.White)
                }
                Text(
                    "$title ›",
                    Modifier.testTag("portrait.details").clickable { open(Sheet.Details) }.padding(vertical = 10.dp),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!short && onComments != null && !social?.hotComment.isNullOrBlank()) {
                    Text(
                        "热评 · ${social.hotComment}",
                        Modifier.clickable(onClick = onComments),
                        color = Color.White,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!short) {
                Column(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 48.dp)) {
                    if (social != null) {
                        Action(Icons.Rounded.Star, social.favorites, "favorite", if (social.favorite) Color(0xFFFFC247) else Color.White) {
                            social.onFavorite(!social.favorite)
                        }
                    }
                    if (onComments != null) {
                        val label =
                            comments
                                ?.items
                                ?.size
                                ?.takeIf { it > 0 }
                                ?.toString() ?: social?.comments ?: "评论"
                        Action(Icons.Rounded.ChatBubble, label, "comments", onClick = onComments)
                    }
                    if (social != null) {
                        Action(Icons.Rounded.Favorite, social.likes, "like", if (social.liked) Tangerine else Color.White) {
                            social.onLike(!social.liked)
                        }
                    }
                    onShare?.let { Action(Icons.Rounded.Share, "分享", "share", onClick = it) }
                }
            }
        }
        if (state.durationMs > 0) {
            val duration = state.durationMs
            val position = seeking ?: state.positionMs
            if (seeking != null) {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 56.dp)
                        .background(Color(0xAA000000), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SeekFrame(previewUri, previewFrame, position.coerceIn(0L, duration - 1), short)
                    Text(
                        "${playerTime(position)} / ${playerTime(duration)}",
                        color = Color.White,
                        fontSize = 18.sp,
                    )
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(48.dp)
                    .testTag("portrait.seek")
                    .semantics {
                        contentDescription = "播放进度"
                        progressBarRangeInfo = ProgressBarRangeInfo((position.toFloat() / duration).coerceIn(0f, 1f), 0f..1f)
                        setProgress {
                            controller.seekTo((it.coerceIn(0f, 1f) * duration).toLong())
                            true
                        }
                    }.pointerInput(controller, index, duration) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            try {
                                seeking = (duration * (down.position.x / size.width).coerceIn(0f, 1f)).toLong()
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.isConsumed) break
                                    seeking = (duration * (change.position.x / size.width).coerceIn(0f, 1f)).toLong()
                                    if (change.changedToUp()) {
                                        change.consume()
                                        seeking?.let(controller::seekTo)
                                        break
                                    }
                                    change.consume()
                                }
                            } finally {
                                seeking = null
                            }
                        }
                    },
                contentAlignment = if (seeking == null) Alignment.BottomStart else Alignment.CenterStart,
            ) {
                val height = if (seeking == null) 2.dp else 14.dp
                val fraction = (position.toFloat() / duration).coerceIn(0f, 1f)
                Spacer(Modifier.fillMaxWidth().height(height).background(Color(0x66FFFFFF)))
                Box(Modifier.fillMaxWidth(fraction).height(height).background(Color(0xDDFFFFFF))) {
                    Spacer(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(5.dp)
                            .height(height)
                            .background(Color.White),
                    )
                }
            }
        }
    }
}

@Composable
private fun Action(
    icon: ImageVector,
    label: String,
    tag: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(54.dp)
            .heightIn(min = 64.dp)
            .testTag("portrait.$tag")
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val action =
            when (tag) {
                "favorite" -> "收藏"
                "like" -> "点赞"
                "comments" -> "评论"
                else -> "分享"
            }
        Icon(icon, action.takeUnless { it == label }, Modifier.size(34.dp), tint)
        Text(label, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun EpisodeBar(
    count: Int,
    clean: Boolean,
    onClean: () -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1C1C1C))
                .testTag("portrait.episodes")
                .clickable(onClick = onOpen)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("选集  ·  全${count}集", Modifier.weight(1f), Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.KeyboardArrowUp, null, Modifier.size(20.dp), Color.White)
        }
        IconButton(onClean, Modifier.testTag("portrait.clean")) {
            Icon(if (clean) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (clean) "退出清屏" else "清屏", tint = Color.White)
        }
    }
}
