package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

internal data class PauseStageLayout(
    val primaryAd: Rect,
    val bannerAd: Rect,
    val video: Rect,
)

/** The reference reserves the left column and the top-right banner for the host's pause ads. */
internal fun pauseStageLayout(
    window: Size,
    safe: Rect,
): PauseStageLayout {
    val content =
        Rect(
            left = maxOf(safe.left, window.width * 0.0675f),
            top = maxOf(safe.top, window.height * 0.174f),
            right = minOf(safe.right, window.width * 0.9325f),
            bottom = minOf(safe.bottom, window.height * 0.874f),
        )
    if (content.isEmpty) return PauseStageLayout(Rect.Zero, Rect.Zero, Rect.Zero)
    val columnFraction = if (window.width > window.height) 1f / 3f else 0.55f
    val width = minOf(content.width * columnFraction, content.height * 0.514f * 16f / 9f)
    val gap = minOf(content.width * 0.021f, content.height * 0.057f)
    val heightPx = (width * 9f / 16f).toInt()
    val video = Rect(content.right - width, content.bottom - heightPx, content.right, content.bottom)
    return PauseStageLayout(
        primaryAd = content.copy(right = video.left - gap),
        bannerAd = Rect(video.left, content.top, video.right, video.top - gap),
        video = video,
    )
}

private val PauseBackdrop = Brush.verticalGradient(listOf(Color(0xFFC6E5EE), Color(0xFFE3F4FC)))
private val CornerRadiusDp = 12.dp

@Composable
internal fun CornerPlaybackBackdrop(
    frame: Rect,
    fraction: Float,
    pauseAlpha: Float,
) {
    Canvas(Modifier.fillMaxSize()) {
        // The actual video surface is behind Compose. Leave the animated viewport open.
        val mask =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addRoundRect(RoundRect(frame, CornerRadius(CornerRadiusDp.toPx() * fraction)))
            }
        drawPath(mask, Color.Black, alpha = fraction)
        drawPath(mask, PauseBackdrop, alpha = pauseAlpha)
    }
}

@Composable
internal fun PauseAdPlaceholders(
    layout: PauseStageLayout,
    opacity: Float,
) {
    Box(
        Modifier
            .atBounds(layout.primaryAd)
            .graphicsLayer { alpha = opacity }
            .background(Color(0xFF314856), RoundedCornerShape(CornerRadiusDp))
            .testTag("playerPausePrimaryAd"),
    )
    Box(
        Modifier
            .atBounds(layout.bannerAd)
            .graphicsLayer { alpha = opacity }
            .background(Color(0xFF85ACBC), RoundedCornerShape(CornerRadiusDp))
            .testTag("playerPauseBannerAd"),
    )
}

@Composable
internal fun CornerPlaybackControls(
    isPaused: Boolean,
    bounds: Rect,
    opacity: Float,
    onRestore: () -> Unit,
) {
    val label =
        stringResource(if (isPaused) R.string.sdk_player_ui_player_playback_resume else R.string.sdk_player_ui_player_playback_expand)
    Box(Modifier.atBounds(bounds).graphicsLayer { alpha = opacity }.clip(RoundedCornerShape(CornerRadiusDp))) {
        PlayerHitTarget(
            modifier = Modifier.matchParentSize().background(if (isPaused) Color.Black.copy(alpha = 0.40f) else Color.Transparent),
            testTag = "playerCornerPlayback",
            contentDescription = label,
            onClick = onRestore,
            onLongClick = null,
        ) {
            if (isPaused) {
                Row(
                    Modifier
                        .background(Color.White.copy(alpha = 0.20f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.sdk_player_ui_player_ic_play), null, Modifier.size(23.dp), tint = Color.White)
                    Text(label, color = Color.White, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                }
            } else {
                Box(Modifier.matchParentSize().padding(8.dp), contentAlignment = Alignment.TopEnd) {
                    Icon(
                        Icons.Filled.Fullscreen,
                        null,
                        Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50)).padding(6.dp),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun Modifier.atBounds(bounds: Rect): Modifier =
    with(LocalDensity.current) {
        absoluteOffset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
            .size(bounds.width.toDp(), bounds.height.toDp())
    }
