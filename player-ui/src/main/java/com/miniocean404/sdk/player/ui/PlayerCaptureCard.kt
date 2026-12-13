package com.miniocean404.sdk.player.ui

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.ui.state.VideoRect
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val cardClock = Handler(Looper.getMainLooper()).asCoroutineDispatcher().immediate
private const val CARD_DURATION_MS = 5_000L

@Composable
internal fun PlayerCaptureCard(
    capture: PlayerCapturedFrame,
    video: VideoRect,
    wide: Boolean,
    onClose: () -> Unit,
    onShare: () -> Unit,
) {
    val motion = remember { Animatable(0f) }
    var flash by remember { mutableStateOf(true) }
    var landed by remember { mutableStateOf(false) }
    var remaining by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(capture) {
        delay(85)
        flash = false
        motion.animateTo(1f, tween(340))
        landed = true
        // 落位后的可操作时间使用主线程实钟；动画帧和测试钟都不会缩短这五秒。
        withContext(cardClock) {
            val end = SystemClock.uptimeMillis() + CARD_DURATION_MS
            while (remaining > 0f) {
                delay(40)
                remaining = ((end - SystemClock.uptimeMillis()).toFloat() / CARD_DURATION_MS).coerceIn(0f, 1f)
            }
            onClose()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val fromX = if (video.empty) 0.dp else with(density) { video.left.toDp() }
        val fromY = if (video.empty) 0.dp else with(density) { video.top.toDp() }
        val fromWidth = if (video.empty) maxWidth else with(density) { video.width.toDp() }
        val fromHeight = if (video.empty) maxHeight else with(density) { video.height.toDp() }
        val aspect = capture.pixels.width.toFloat() / capture.pixels.height
        val startWidth = minOf(fromWidth, fromHeight * aspect)
        val startHeight = startWidth / aspect
        val width = minOf(112.dp, maxWidth * .25f, maxHeight * .4f * aspect)
        val height = width / aspect
        val rows = ((maxHeight - 188.dp) / 48.dp).toInt().coerceIn(1, 3)
        val center =
            if (wide) {
                maxHeight / 2 - 14.dp +
                    (if (rows == 2) minOf(56.dp, (maxHeight - 188.dp) / 2) / 2 else 0.dp)
            } else {
                maxHeight / 2
            }
        val x = (maxWidth - (if (wide) 115.dp else 117.dp) - 8.dp - width).coerceAtLeast(8.dp)
        val y = (center - height / 2).coerceIn(8.dp, (maxHeight - height - 48.dp).coerceAtLeast(8.dp))
        val backing = Color.Black.copy(alpha = .88f)
        if (landed) {
            Column(
                Modifier
                    .offset(x - 8.dp, y - 8.dp)
                    .testTag("playerCaptureCard")
                    .background(backing, RoundedCornerShape(4.dp))
                    .padding(8.dp),
            ) {
                Box(Modifier.size(width, height).testTag("playerCaptureCardShare").clickable(onClick = onShare)) {
                    CapturePhoto(capture, Modifier.fillMaxSize())
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painterResource(R.drawable.sdk_player_ui_player_portrait_share),
                            null,
                            Modifier.size(13.dp),
                            tint = Color.White,
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(stringResource(R.string.sdk_player_ui_player_capture_tap_share), color = Color.White, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(7.dp))
                Box(
                    Modifier
                        .width(width)
                        .height(24.dp)
                        .testTag("playerCaptureVideo")
                        .background(Color.White.copy(alpha = .12f), RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.sdk_player_ui_player_capture_video), color = Color.White, fontSize = 10.sp)
                }
            }
            Canvas(Modifier.offset(x + width + 8.dp, y + height / 2 - 8.dp).size(8.dp, 16.dp)) {
                val pointer =
                    Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, size.height / 2)
                        lineTo(0f, size.height)
                        close()
                    }
                drawPath(pointer, backing)
            }
            Box(
                Modifier
                    .offset(x + width + 6.dp - 24.dp, y - 6.dp - 24.dp)
                    .size(48.dp)
                    .testTag("playerCaptureCardClose")
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(24.dp)
                        .testTag("playerCaptureCountdown")
                        .background(Color(0xFF191921), CircleShape)
                        .drawBehind {
                            val stroke = 2.dp.toPx()
                            drawArc(
                                Color(0xFF96969F),
                                -90f,
                                -360f * remaining,
                                false,
                                Offset(stroke / 2, stroke / 2),
                                Size(size.width - stroke, size.height - stroke),
                                style = Stroke(stroke, cap = StrokeCap.Round),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.sdk_player_ui_player_ic_close),
                        stringResource(R.string.sdk_player_ui_player_panel_close),
                        Modifier.size(16.dp),
                        tint = Color.White,
                    )
                }
            }
        } else {
            CapturePhoto(
                capture,
                Modifier.size(startWidth, startHeight).graphicsLayer {
                    val t = motion.value
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = 1f + (width / startWidth - 1f) * t
                    scaleY = scaleX
                    translationX = lerp(fromX + (fromWidth - startWidth) / 2, x, t).toPx()
                    translationY = lerp(fromY + (fromHeight - startHeight) / 2, y, t).toPx()
                },
            )
        }
        if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = .78f)))
    }
}

/** 两层随同一图层缩放，快门首帧不必在主线程新建整张合成位图。 */
@Composable
private fun CapturePhoto(
    capture: PlayerCapturedFrame,
    modifier: Modifier,
) {
    Box(modifier.testTag("playerCaptureThumbnail")) {
        Image(capture.pixels.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        capture.comments?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
    }
}
