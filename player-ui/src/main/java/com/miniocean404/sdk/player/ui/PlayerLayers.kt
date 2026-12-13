@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.miniocean404.sdk.player.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.state.HoldGestureHint
import com.miniocean404.sdk.player.ui.state.LockVisibility
import com.miniocean404.sdk.player.ui.state.PlayerActions
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import kotlin.math.abs

private val PillShape = RoundedCornerShape(50)
private const val NET_SPEED_CENTER_DELAY_MS = 300L
private val MinSideTouchTarget = 48.dp

internal const val LOCK_TOGGLE_TAG = "playerLockToggle"

internal const val ROTATE_TAG = "playerRotate"

@Composable
private fun HintPill(
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .shadow(4.dp, PillShape)
            .background(Color.Black.copy(alpha = OVERLAY_PILL_ALPHA), PillShape)
            .padding(horizontal = playerDim(R.dimen.sdk_player_ui_vs_20), vertical = playerDim(R.dimen.sdk_player_ui_vs_5)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun HintPillLayer(content: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        HintPill(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = playerDim(R.dimen.sdk_player_ui_vs_60)),
            content = content,
        )
    }
}

@Composable
internal fun PlayerTipLayer(state: PlayerUiState) {
    if (!state.tipVisible) return
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (state.tipLoading) {
                ContainedLoadingIndicator(
                    containerColor = Color.White.copy(alpha = 0.2f),
                    indicatorColor = Color.White,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.sdk_player_ui_ic_warning),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(48.dp),
                )
            }
            if (state.tipMsg.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = state.tipMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }
    }
}

@Composable
internal fun PlayerSlideHint(state: PlayerUiState) {
    val visible = state.slideHintVisible
    val opacity by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec =
            tween(
                durationMillis = if (visible) PLAYER_HINT_IN_MS else PLAYER_HINT_OUT_MS,
                easing = if (visible) PLAYER_ENTER_EASING else PLAYER_EXIT_EASING,
            ),
        label = "slideHintOpacity",
    )
    if (!visible && opacity == 0f) return
    val thin = state.slideHintThin
    val brightness = state.slideHintBrightness
    val label =
        stringResource(if (brightness) R.string.sdk_player_ui_player_picture_brightness else R.string.sdk_player_ui_player_gesture_volume)
    val percent = stringResource(R.string.sdk_player_ui_player_gesture_percent, (state.slideHintFraction * 100).toInt())
    val tag = (if (brightness) "playerBrightnessHint" else "playerVolumeHint") + if (thin) "Thin" else "Wide"
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // 原图的 530 × 105 胶囊和 530 × 16 细条共用同一上边缘，按播放器短边换算。
        val unit = minOf(maxWidth, maxHeight) / 1080
        val shape = remember { MutableTransitionState(false) }.apply { targetState = thin }
        val collapse by rememberTransition(shape, label = "slideHintShape").animateFloat(
            transitionSpec = { spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 800f) },
            label = "slideHintCollapse",
        ) { collapsed -> if (collapsed) 1f else 0f }
        val height = lerp(unit * 105, unit * 16, collapse)
        Box(
            Modifier
                .padding(top = unit * 42)
                .size(width = unit * 530, height = height)
                .graphicsLayer { alpha = opacity }
                .clip(PillShape)
                .background(Color.White.copy(alpha = 0.16f))
                .testTag(tag)
                .semantics {
                    contentDescription = label
                    stateDescription = percent
                    progressBarRangeInfo = ProgressBarRangeInfo(state.slideHintFraction, 0f..1f)
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(
                    Color.White,
                    size = Size(size.width * state.slideHintFraction, size.height),
                )
            }
            if (collapse < 1f) {
                Icon(
                    painterResource(
                        if (brightness) R.drawable.sdk_player_ui_player_ic_brightness else R.drawable.sdk_player_ui_player_ic_volume,
                    ),
                    contentDescription = null,
                    modifier =
                        Modifier
                            .padding(start = unit * 37)
                            .requiredSize(unit * 76)
                            .graphicsLayer { alpha = 1f - collapse },
                    tint = Color.Black.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
internal fun PlayerSeekHint(state: PlayerUiState) {
    PlayerHintVisibility(visible = state.seekHintVisible && !state.dragging) {
        HintPillLayer {
            Image(
                painter =
                    painterResource(
                        if (state.seekHintForward) {
                            R.drawable.sdk_player_ui_player_ic_params_time_end
                        } else {
                            R.drawable.sdk_player_ui_player_ic_params_time_start
                        },
                    ),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier.size(playerDim(R.dimen.sdk_player_ui_vs_50)),
            )
            Spacer(Modifier.width(playerDim(R.dimen.sdk_player_ui_vs_20)))
            Text(
                text = state.seekHintText,
                color = Color.White,
                fontSize = playerTextSize(R.dimen.sdk_player_ui_ts_30),
            )
        }
    }
}

@Composable
internal fun PlayerSeekDragScrim(state: PlayerUiState) {
    if (state.dragging && state.duration > 0) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).testTag("playerSeekPreviewScrim"))
    }
}

@Composable
internal fun PlayerSeekDragHint(state: PlayerUiState) {
    if (!state.dragging || state.duration <= 0) return
    val targetMs = state.seekPreviewOrPosition
    val progress = targetMs.toFloat() / state.duration
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.offset(y = (-2).dp).testTag("playerSeekPreview"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = UiPlayerUtils.stringForTime(targetMs),
                color = Color.White,
                style = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            Spacer(Modifier.height(12.dp))
            Canvas(
                Modifier
                    .size(width = 120.dp, height = 2.dp)
                    .testTag("playerSeekPreviewProgress")
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
            ) {
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(Color.White.copy(alpha = 0.3f), cornerRadius = radius)
                if (progress > 0f) {
                    drawRoundRect(Color.White, size = Size(size.width * progress, size.height), cornerRadius = radius)
                }
            }
        }
    }
}

@Composable
internal fun PlayerDanmuSelectedHint(state: PlayerUiState) {
    val visible = state.danmuSelectedHintVisible
    LaunchedEffect(visible) {
        if (visible) {
            kotlinx.coroutines.delay(2_000)
            state.showDanmuSelectedHint(false)
        }
    }
    if (!visible) return
    val wideLayout = shouldUsePlayerWideLayout(playerLayoutSize(), state.previewMode)
    val topInset =
        when {
            state.previewMode -> WindowInsets(0, 0, 0, 0)
            wideLayout -> WindowInsets.displayCutout
            else -> WindowInsets.safeDrawing
        }
    BoxWithConstraints(
        Modifier.fillMaxSize().windowInsetsPadding(topInset.only(WindowInsetsSides.Top)),
        contentAlignment = Alignment.TopCenter,
    ) {
        val unit = minOf(maxWidth, maxHeight) / 1080
        val hintWidth = minOf(maxOf(unit * 708, 220.dp), maxWidth - unit * 32)
        // 两侧要容纳标题、播放模式和快捷键，中央空间不足时放到对应顶栏下方。
        val topControlsVisible = state.previewMode || state.topLeftVisible || state.topRightVisible
        val clearsTopControls = wideLayout && (maxWidth - hintWidth) / 2 >= 300.dp
        val top =
            if (topControlsVisible && !clearsTopControls) {
                minOf(if (wideLayout) 76.dp else TopBarActionSize, maxHeight / 2)
            } else {
                unit * 42
            }
        Box(
            Modifier
                .padding(top = top)
                .width(hintWidth)
                .heightIn(min = unit * 105)
                .background(Color(0xCC0F0F0F), PillShape)
                .padding(horizontal = unit * 40, vertical = unit * 10),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.sdk_player_ui_danmu_selected_hint),
                color = Color.White,
                style = TextStyle(fontSize = (unit.value * 39).coerceAtLeast(11f).sp, fontWeight = FontWeight.Medium),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("playerDanmuSelectedHint"),
            )
        }
    }
}

@Composable
internal fun PlayerDoubleTapPaused(state: PlayerUiState) {
    if (!state.doubleTapPaused) return
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val unit = minOf(maxWidth, maxHeight) / 1080
        Row(
            Modifier
                .widthIn(min = unit * 255, max = maxWidth - unit * 32)
                .heightIn(min = unit * 105)
                .testTag("playerDoubleTapPaused")
                .semantics { liveRegion = LiveRegionMode.Polite }
                .background(Color.Black, RoundedCornerShape(unit * 20))
                .padding(horizontal = unit * 37, vertical = unit * 12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(unit * 12, Alignment.CenterHorizontally),
        ) {
            Icon(painterResource(R.drawable.sdk_player_ui_player_ref_pause), null, Modifier.size(unit * 54), tint = Color.White)
            Text(
                text = stringResource(R.string.sdk_player_ui_player_double_tap_paused),
                color = Color.White,
                style = TextStyle(fontSize = (unit.value * 35).coerceAtLeast(11f).sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PlayerLoadingLayer(state: PlayerUiState) {
    if (!state.loadingVisible) return
    Box(Modifier.fillMaxSize()) {
        CircularProgressIndicator(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .size(playerDim(R.dimen.sdk_player_ui_vs_50)),
            color = Color.White,
        )
        Text(
            text = state.netSpeedTopRight,
            color = Color.White,
            fontSize = playerTextSize(R.dimen.sdk_player_ui_ts_20),
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .offset(y = playerDim(R.dimen.sdk_player_ui_vs_50) / 2 + playerDim(R.dimen.sdk_player_ui_vs_10)),
        )
    }
}

@Composable
internal fun PlayerNetSpeedCenter(state: PlayerUiState) {
    val target = state.netSpeedCenterVisible && !state.tipVisible
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(target) {
        if (!target) {
            visible = false
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(NET_SPEED_CENTER_DELAY_MS)
        visible = true
    }
    if (!visible) return
    Box(Modifier.fillMaxSize()) {
        Text(
            text = state.netSpeedCenter,
            color = Color.White,
            fontSize = playerTextSize(R.dimen.sdk_player_ui_ts_20),
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .offset(y = playerDim(R.dimen.sdk_player_ui_vs_40)),
        )
    }
}

@Composable
internal fun PlayerSideButtons(
    state: PlayerUiState,
    actions: PlayerActions,
    iconBox: Dp,
    wideLayout: Boolean,
    availableHeight: Dp,
) {
    if (state.lockState == LockVisibility.GONE) return
    val shown = state.lockState == LockVisibility.SHOWN
    val edge = if (wideLayout) 52.dp else 4.dp
    val iconSize = if (wideLayout) 26.dp else minOf(26.dp, iconBox * 0.55f)
    Box(Modifier.fillMaxSize()) {
        if (wideLayout) {
            SideButton(
                iconRes = if (state.locked) R.drawable.sdk_player_ui_player_ref_lock else R.drawable.sdk_player_ui_player_ref_unlock,
                contentDescription = stringResource(R.string.sdk_player_ui_player_lock),
                startSide = true,
                edge = 50.dp,
                iconSize = 30.dp,
                visible = shown,
                offsetY = -14.dp,
                testTag = LOCK_TOGGLE_TAG,
                onClick = actions::onLockClicked,
            )
            val topClearance = 80.dp
            val bottomClearance = 108.dp
            val shortcutSpace = availableHeight - topClearance - bottomClearance
            if (shortcutSpace < MinSideTouchTarget) return@Box
            val rows = (shortcutSpace / MinSideTouchTarget).toInt().coerceAtMost(3)
            val spacing = (shortcutSpace / rows).coerceAtMost(56.dp)
            val shortcutCenter = (topClearance - bottomClearance) / 2
            val cameraCenter = if (rows == 2) shortcutCenter + spacing / 2 else shortcutCenter
            actions.mediaActions?.let { media ->
                SideButton(
                    iconRes = R.drawable.sdk_player_ui_player_ref_share,
                    contentDescription = stringResource(R.string.sdk_player_ui_player_chrome_share),
                    startSide = false,
                    edge = if (rows == 1) edge + MinSideTouchTarget + 4.dp else edge,
                    iconSize = iconSize,
                    visible = shown && !state.locked,
                    offsetY = if (rows == 1) cameraCenter else cameraCenter - spacing,
                    testTag = "playerSideShare",
                    onClick = media::shareVideo,
                )
                SideButton(
                    iconRes = R.drawable.sdk_player_ui_player_ref_capture,
                    contentDescription = stringResource(R.string.sdk_player_ui_player_chrome_capture),
                    startSide = false,
                    edge = edge,
                    iconSize = iconSize,
                    visible = shown && !state.locked,
                    offsetY = cameraCenter,
                    testTag = "playerSideCapture",
                    onClick = media::saveVideoFrame,
                )
            }
            if (rows == 3) {
                SideButton(
                    iconRes = R.drawable.sdk_player_ui_player_ref_side_more,
                    contentDescription = stringResource(R.string.sdk_player_ui_player_menu_more),
                    startSide = false,
                    edge = edge,
                    iconSize = 28.dp,
                    visible = shown && !state.locked,
                    offsetY = shortcutCenter + spacing + 1.dp,
                    testTag = "playerSideMore",
                    onClick = actions::onParamsClicked,
                )
            }
        } else if (availableHeight >= 144.dp || state.locked) {
            if (!state.isPortrait && !state.locked) {
                actions.mediaActions?.let { media ->
                    SideButton(
                        iconRes = R.drawable.sdk_player_ui_player_ref_capture,
                        contentDescription = stringResource(R.string.sdk_player_ui_player_chrome_capture),
                        startSide = false,
                        edge = 54.dp,
                        iconSize = iconSize,
                        visible = shown,
                        offsetY = 0.dp,
                        testTag = "playerSideCapture",
                        onClick = media::saveVideoFrame,
                    )
                }
            }
            SideButton(
                iconRes = R.drawable.sdk_player_ui_ic_player_rotate,
                contentDescription =
                    stringResource(
                        if (state.isPortrait) {
                            R.string.sdk_player_ui_player_rotate_landscape
                        } else {
                            R.string.sdk_player_ui_player_rotate_portrait
                        },
                    ),
                startSide = true,
                edge = edge,
                iconSize = iconSize,
                visible = shown && !state.locked,
                offsetY = 0.dp,
                testTag = ROTATE_TAG,
                onClick = actions::onRotateClicked,
            )
            SideButton(
                iconRes = if (state.locked) R.drawable.sdk_player_ui_player_ref_lock else R.drawable.sdk_player_ui_player_ref_unlock,
                contentDescription = stringResource(R.string.sdk_player_ui_player_lock),
                startSide = false,
                edge = edge,
                iconSize = iconSize,
                visible = shown,
                offsetY = 0.dp,
                testTag = LOCK_TOGGLE_TAG,
                onClick = actions::onLockClicked,
            )
        }
    }
}

@Composable
private fun BoxScope.SideButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    startSide: Boolean,
    edge: Dp,
    iconSize: Dp,
    visible: Boolean,
    offsetY: Dp,
    testTag: String,
    onClick: () -> Unit,
) {
    val sideAlpha = playerSideAlpha(visible)
    val sideScale = playerSideScale(visible)
    Box(
        modifier =
            Modifier
                .align(if (startSide) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(start = if (startSide) edge else 0.dp, end = if (startSide) 0.dp else edge)
                .offset(y = offsetY)
                .size(iconSize.coerceAtLeast(MinSideTouchTarget))
                .playerSideEffect(alpha = sideAlpha, scale = sideScale),
        contentAlignment = Alignment.Center,
    ) {
        if (visible) {
            PlayerHitTarget(
                modifier = Modifier.fillMaxSize(),
                testTag = testTag,
                contentDescription = contentDescription,
                onClick = onClick,
                onLongClick = null,
            ) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                )
            }
        } else {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
internal fun PlayerSpeedBoostHint(state: PlayerUiState) {
    val activeHint = state.holdGestureHint
    var lastHint by remember { mutableStateOf(HoldGestureHint.Forward) }
    if (activeHint != null) SideEffect { lastHint = activeHint }
    PlayerHintVisibility(visible = state.speedBoostVisible && !state.tipVisible) {
        val hint = activeHint ?: lastHint
        val directional = hint == HoldGestureHint.Forward || hint == HoldGestureHint.Rewind
        val playerSize = playerLayoutSize()
        // 原图的长按倍速胶囊以 1080 px 短边为基准，较长的倍率仍可撑宽胶囊。
        val minWidth = if (directional) minOf(playerSize.width, playerSize.height) / 1080 * 273 else 0.dp
        Box(
            Modifier.fillMaxSize().padding(top = 16.dp).testTag("playerSpeedBoostHint"),
            contentAlignment = Alignment.TopCenter,
        ) {
            val original = formatPlaybackSpeed(state.speedOld)
            val speed = formatPlaybackSpeed(state.speedBoostValue)
            val label =
                when (hint) {
                    HoldGestureHint.Forward, HoldGestureHint.Rewind -> speed
                    HoldGestureHint.ReleaseToLock -> stringResource(R.string.sdk_player_ui_player_hold_release_to_lock, speed)
                    HoldGestureHint.Locked -> stringResource(R.string.sdk_player_ui_player_hold_locked, speed)
                    HoldGestureHint.SlideToRestore -> stringResource(R.string.sdk_player_ui_player_hold_slide_to_restore, original)
                    HoldGestureHint.ReleaseToRestore -> stringResource(R.string.sdk_player_ui_player_hold_release_to_restore, original)
                    HoldGestureHint.Restored -> stringResource(R.string.sdk_player_ui_player_hold_restored, original)
                }
            Row(
                modifier =
                    Modifier
                        .testTag("playerHoldGestureHint")
                        .widthIn(min = minWidth)
                        .heightIn(min = 34.dp)
                        .background(Color.Black.copy(alpha = 0.72f), PillShape)
                        .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hint == HoldGestureHint.SlideToRestore) {
                    HoldDirectionTriangles(HoldArrow.Down, Modifier)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = label,
                    color = Color.White,
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    modifier =
                        Modifier
                            .testTag("playerHoldGestureHintText")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (directional) {
                    Spacer(Modifier.width(4.dp))
                    HoldDirectionTriangles(
                        if (hint == HoldGestureHint.Rewind) HoldArrow.Left else HoldArrow.Right,
                        Modifier.testTag("playerSpeedBoostTriangles"),
                    )
                }
            }
        }
    }
}

internal enum class HoldArrow(
    val rotation: Float,
) {
    Right(0f),
    Left(180f),
    Down(90f),
    Up(-90f),
}

@Composable
internal fun HoldDirectionTriangles(
    direction: HoldArrow,
    modifier: Modifier,
) {
    val phase by rememberInfiniteTransition(label = "holdArrow").animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(720, easing = LinearEasing)),
        label = "holdArrowPhase",
    )
    val triangle = painterResource(R.drawable.sdk_player_ui_player_ic_play)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
        repeat(if (direction == HoldArrow.Down || direction == HoldArrow.Up) 1 else 3) { index ->
            Image(
                painter = triangle,
                contentDescription = null,
                modifier =
                    Modifier.size(17.dp).graphicsLayer {
                        rotationZ = direction.rotation
                        val step = if (direction == HoldArrow.Left) 2 - index else index
                        val distance = abs(phase - step)
                        val brightness = (1f - minOf(distance, 3f - distance)).coerceAtLeast(0f)
                        alpha = 0.2f + 0.8f * brightness
                        if (direction == HoldArrow.Down) translationY = 3.dp.toPx() * (1f - brightness)
                    },
            )
        }
    }
}
