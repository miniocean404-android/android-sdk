@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.miniocean404.sdk.player.ui

import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import com.miniocean404.sdk.player.ui.controller.CornerPlayback
import com.miniocean404.sdk.player.ui.controller.VideoPlayerController
import com.miniocean404.sdk.player.ui.state.VideoRect
import androidx.compose.ui.geometry.lerp as lerpRect

/**
 * 播放器 UI 的根节点。
 *
 * 三个必须保留的原生 View（弹幕式字幕 / media3 字幕 / 歌词）通过 [AndroidView] 桥接，
 * 层级顺序与改造前 ComposeVideoController 的 addView 顺序保持一致：
 * 字幕 → media3 字幕 → 歌词 → Compose 控件层，后者盖在前者之上。
 */
@Composable
internal fun PlayerSurfaceHost(controller: VideoPlayerController) {
    val cfg = controller.playerConfig
    val codecFlow = controller.videoCodecFlow
    val decodeFlow = remember(cfg, codecFlow) { controller.config.decodeChoiceFlow(cfg) }
    val decodeChoice by decodeFlow.collectAsState(
        initial = remember(cfg) { controller.config.decodeChoiceNow(cfg) },
    )
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .onSizeChanged { controller.onHostSizeChanged(it.width, it.height) },
    ) {
        val state = controller.state
        val corner = controller.cornerPlayback
        val cornerMotion = tween<Float>(durationMillis = 360, easing = FastOutSlowInEasing)
        val fraction by animateFloatAsState(
            targetValue = if (corner == null) 0f else 1f,
            animationSpec = cornerMotion,
            label = "cornerPlayback",
        )
        val pauseAlpha by animateFloatAsState(
            targetValue = if (corner == CornerPlayback.Paused) 1f else 0f,
            animationSpec = cornerMotion,
            label = "pauseBackdrop",
        )
        val movingToCorner = fraction > 0f || corner != null
        val rect = state.videoRect
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val insets = WindowInsets.safeDrawing
        val window = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val safe =
            Rect(
                insets.getLeft(density, layoutDirection).toFloat(),
                insets.getTop(density).toFloat(),
                window.width - insets.getRight(density, layoutDirection),
                window.height - insets.getBottom(density),
            )
        val stage = remember(window, safe) { pauseStageLayout(window, safe) }
        val source =
            if (rect.empty) {
                Rect(Offset.Zero, window)
            } else {
                Rect(
                    rect.left.toFloat(),
                    rect.top.toFloat(),
                    (rect.left + rect.width).toFloat(),
                    (rect.top + rect.height).toFloat(),
                )
            }
        val scaleInCorner =
            if (source.isEmpty || stage.video.isEmpty) {
                1f
            } else {
                minOf(stage.video.width / source.width, stage.video.height / source.height)
            }
        val scale = lerp(1f, scaleInCorner, fraction)
        val offsetX = fraction * (stage.video.center.x - source.center.x * scaleInCorner)
        val offsetY = fraction * (stage.video.center.y - source.center.y * scaleInCorner)
        val frame = lerpRect(source, stage.video, fraction)
        SideEffect { controller.positionVideoFrame(scale, offsetX, offsetY, 1f - fraction) }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
            },
        ) {
            Box(Modifier.videoRectLayout(rect)) {
                AndroidView(
                    factory = { adopt(controller.subtitleView) },
                    modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                )
            }
            AndroidView(
                factory = { adopt(controller.exoSubtitleView) },
                modifier = Modifier.videoRectLayout(rect),
            )
            AndroidView(
                factory = { adopt(controller.lyricView) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!movingToCorner) {
            PlayerOverlay(
                state = state,
                actions = controller.actions,
                decodeChoice = decodeChoice,
                gestureHandler = controller.gestureHandler,
                gestureSession = controller.gestureActions::beginSession,
                onTapPending = controller::onGestureTapPending,
                onHoldSettingChange = controller.gestureActions::changeHoldSetting,
                canPlayInCorner = controller.canUseCornerPlayback(),
                onPlayInCorner = { controller.showCornerPlayback(CornerPlayback.Playing) },
            )
        } else {
            CornerPlaybackBackdrop(frame, fraction, pauseAlpha)
            if (corner == CornerPlayback.Paused) {
                PauseAdPlaceholders(stage, opacity = ((fraction - 0.8f) / 0.2f).coerceIn(0f, 1f))
            }
            if (corner != null && fraction > 0.8f) {
                CornerPlaybackControls(
                    isPaused = corner == CornerPlayback.Paused,
                    bounds = frame,
                    opacity = ((fraction - 0.8f) / 0.2f).coerceIn(0f, 1f),
                    onRestore = controller::restoreCornerPlayback,
                )
            }
        }
        if (controller.danmuComposer.isOpen) {
            key(controller.danmuComposer.opening) {
                PlayerDanmuComposer(controller.danmuComposer, controller.sendDanmu)
            }
        }
        controller.state.castSheet?.let { sheet ->
            CastSheet(sheet, controller.state::dismissCastSheet)
        }
    }
}

/**
 * AndroidView 会复用同一批 View 实例，重新挂载前先脱离旧 parent，
 * 否则抛 "The specified child already has a parent"。
 */
private fun <T : View> adopt(view: T): T {
    (view.parent as? ViewGroup)?.removeView(view)
    return view
}

private fun Modifier.videoRectLayout(rect: VideoRect): Modifier =
    layout { measurable, constraints ->
        val hostWidth = constraints.maxWidth
        val hostHeight = constraints.maxHeight
        if (rect.empty) {
            val placeable = measurable.measure(constraints)
            return@layout layout(hostWidth, hostHeight) { placeable.place(0, 0) }
        }
        val placeable = measurable.measure(Constraints.fixed(rect.width, rect.height))
        layout(hostWidth, hostHeight) { placeable.place(rect.left, rect.top) }
    }
