package com.miniocean404.sdk.player.ui

import android.content.res.Configuration
import androidx.annotation.DimenRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.AdaptiveWindowSize
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.ui.cast.DLNACastManager
import com.miniocean404.sdk.player.ui.state.ParamsChoice
import com.miniocean404.sdk.player.ui.state.ParamsPanel
import com.miniocean404.sdk.player.ui.state.PlayerActions
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import kotlinx.coroutines.delay

@Composable
internal fun PlayerOverlay(
    state: PlayerUiState,
    actions: PlayerActions,
    decodeChoice: ParamsChoice,
    gestureHandler: VideoGestureHandler,
    gestureSession: (width: Int, height: Int, screenWidth: Int, downY: Float) -> VideoGestureSession,
    onTapPending: () -> Unit,
    onHoldSettingChange: (HoldGestureSetting, Boolean) -> Unit,
    canPlayInCorner: Boolean,
    onPlayInCorner: () -> Unit,
) {
    if (playerInSystemPictureInPicture()) return
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .videoGestureLayer(
                handler = gestureHandler,
                sessionProvider = { size, downY ->
                    val sizeW = size.width
                    val sizeH = size.height
                    if (state.overlayPanelOpen || sizeW <= 0 || sizeH <= 0) {
                        null
                    } else {
                        gestureSession(sizeW, sizeH, sizeW, downY)
                    }
                },
                onTapPending = onTapPending,
            ),
    ) {
        val layout = remember(maxWidth, maxHeight) { classifyWindowSize(maxWidth, maxHeight) }
        CompositionLocalProvider(LocalPlayerSize provides layout) {
            val wideLayout = shouldUsePlayerWideLayout(layout, state.previewMode)
            val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
            val showControls = !state.modalPanelOpen && !state.holdGestureActive
            val canCast =
                state.canCastCurrentMedia || DLNACastManager
                    .get()
                    .playback.state
                    .collectAsState()
                    .value.active != null
            val onCast = if (canCast) actions::onCastClicked else null
            val slideFromEnd = !state.previewMode && layout.widthClass != WindowWidthClass.Compact
            PlayerTipLayer(state)
            PlayerSeekDragScrim(state)
            if (showControls) {
                PlayerFadeVisibility(
                    visible = state.infoOsdVisible && (!state.previewMode || state.controlsVisible),
                    enterMs = PLAYER_OSD_IN_MS,
                    exitMs = PLAYER_OSD_OUT_MS,
                ) {
                    PlayerInfoOsd(state, actions, maxWidth)
                }
                PlayerSlideVisibility(
                    visible = state.previewMode || state.topLeftVisible || state.topRightVisible,
                    fromTop = true,
                ) {
                    PlayerTopBar(state, actions, wideLayout, canPlayInCorner, onPlayInCorner, onCast)
                }
                PlayerSlideVisibility(
                    visible = state.controlsVisible,
                    fromTop = false,
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    PlayerBottomBar(state, actions, wideLayout)
                }
            }
            PlayerSlideHint(state)
            PlayerSeekHint(state)
            PlayerFadeVisibility(
                visible = state.loadingVisible && !state.tipVisible,
                enterMs = PLAYER_OSD_IN_MS,
                exitMs = if (state.tipVisible) 0 else PLAYER_OSD_OUT_MS,
            ) {
                PlayerLoadingLayer(state)
            }
            PlayerNetSpeedCenter(state)
            if (showControls) {
                if (!state.previewMode) {
                    PlayerSideButtons(state, actions, TopBarActionSize, wideLayout, maxHeight)
                }
            }
            PlayerSeekDragHint(state)
            PlayerDoubleTapPaused(state)
            PlayerSpeedBoostHint(state)
            PlayerDanmuSelectedHint(state)

            state.selectDialog?.let { dialogState ->
                PlayerSelectDialog(
                    dialogState = dialogState,
                    onDismiss = state::dismissSelectDialog,
                )
            }

            LaunchedEffect(state.modalPanelOpen, state.captureCard) {
                if (state.modalPanelOpen) state.dismissCapture()
            }
            state.captureCard?.takeUnless { state.modalPanelOpen }?.let { capture ->
                key(capture) {
                    PlayerCaptureCard(
                        capture,
                        state.videoRect,
                        wideLayout,
                        onClose = { if (state.captureCard === capture) state.dismissCapture() },
                        onShare = {
                            if (state.captureCard === capture) state.openImageShare(PlayerImageShare.Screenshot(capture))
                        },
                    )
                }
            }
            actions.mediaActions?.let { media ->
                when (val share = state.imageShare) {
                    // 矮分屏给底部抽屉整页滚动，避免固定目标栏挤掉选图区域。
                    is PlayerImageShare.Film -> {
                        FilmSharePanel(share, media, wideLayout && maxHeight >= 280.dp, state::dismissSharePanel)
                    }

                    is PlayerImageShare.Screenshot -> {
                        ScreenshotSharePanel(
                            share.capture,
                            media,
                            portrait,
                            state::dismissSharePanel,
                        )
                    }

                    null -> {
                        Unit
                    }
                }
            }

            state.trackSheet?.let { sheet ->
                if (slideFromEnd) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
                PlayerTracksSheet(sheet, slideFromEnd, state::dismissTrackSheet)
            }

            val panelState = if (state.paramsSheet != null) rememberSaveableStateHolder() else null
            state.visibleParamsSheet?.let { sheet ->
                requireNotNull(panelState).SaveableStateProvider(state.paramsPanel) {
                    when (state.paramsPanel) {
                        ParamsPanel.More -> {
                            PlayerParamsSheet(
                                sheet = sheet,
                                osdVisible = state.infoOsdVisible,
                                slideFromEnd = slideFromEnd,
                                onDismiss = state::dismissParamsSheet,
                                onOpenSpeed = { state.openParamsSheet(sheet, ParamsPanel.Speed) },
                                onOpenMisc = { state.openParamsSheet(sheet, ParamsPanel.Misc) },
                                onOpenShare = { actions.mediaActions?.openFilmShare() },
                                onCast = onCast,
                                onWriteDanmu = if (state.previewMode && state.danmuOpen) actions::onDanmuComposeClicked else null,
                                onCapture = if (portrait) actions.mediaActions?.let { it::saveVideoFrame } else null,
                                onHoldSettingChange = onHoldSettingChange,
                                actions = actions,
                            )
                        }

                        ParamsPanel.Speed -> {
                            PlayerSpeedPanel(
                                sheet = sheet,
                                slideFromEnd = slideFromEnd,
                                onHoldSettingChange = onHoldSettingChange,
                                onDismiss = state::backFromParamsPanel,
                            )
                        }

                        ParamsPanel.Misc -> {
                            PlayerMiscSheet(
                                sheet = sheet,
                                decodeChoice = decodeChoice,
                                osdVisible = state.infoOsdVisible,
                                slideFromEnd = slideFromEnd,
                                onDismiss = state::backFromParamsPanel,
                                actions = actions,
                            )
                        }
                    }
                }
            }

            state.danmuSettingSheet?.let { sheet ->
                PlayerDanmuToolbox(
                    sheet = sheet,
                    mode = state.danmuMode,
                    slideFromEnd = slideFromEnd && maxWidth > maxHeight,
                    height = maxHeight,
                    onDismiss = state::dismissDanmuSettingSheet,
                )
            }
            state.danmuSearchSheet?.let { sheet ->
                DanmuSearchSheet(sheet) { state.dismissDanmuSearchSheet() }
            }
            state.subtitleSheet?.let { sheet ->
                SubtitleSheet(sheet) { state.dismissSubtitleSheet() }
            }
            state.subtitleSearchSheet?.let { sheet ->
                SubtitleSearchSheet(sheet) { state.dismissSubtitleSearchSheet() }
            }
        }
    }

    LaunchedEffect(state.seekHintVisible, state.seekHintText) {
        if (state.seekHintVisible) {
            delay(1000)
            actions.hideSeekHint()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { actions.refreshSystemInfo() }
                .onFailure { PlayerLog.e("echo-osd-refresh-failed: $it") }
            delay(1000)
        }
    }
}

private val LocalPlayerSize = staticCompositionLocalOf<AdaptiveWindowSize?> { null }

@Composable
internal fun playerLayoutSize(): AdaptiveWindowSize = LocalPlayerSize.current ?: currentAdaptiveWindow().size

/** The full two-row controls need at least 720 dp even in a medium-width pane. */
internal fun shouldUsePlayerWideLayout(
    size: AdaptiveWindowSize,
    previewMode: Boolean,
): Boolean = !previewMode && size.width >= 720.dp && size.width > size.height

@Composable
internal fun playerDim(
    @DimenRes id: Int,
): Dp = dimensionResource(id)

@Composable
internal fun playerTextSize(
    @DimenRes id: Int,
): TextUnit = with(LocalDensity.current) { dimensionResource(id).toSp() }

@Composable
internal fun playerEdgePadding(): Dp = if (playerLayoutSize().widthClass == WindowWidthClass.Compact) 16.dp else 48.dp

@Composable
internal fun PlayerMenuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    textColor: Color = Color.White,
    @DimenRes textSizeId: Int = R.dimen.sdk_player_ui_ts_20,
) {
    var pressed by remember { mutableStateOf(false) }
    val tap = onClick
    val longPress = onLongClick
    val buttonModifier =
        modifier
            .heightIn(min = 48.dp)
            .semantics {
                role = Role.Button
                this.onClick {
                    tap()
                    true
                }
                if (longPress != null) {
                    this.onLongClick {
                        longPress()
                        true
                    }
                }
            }.pointerInput(tap, longPress) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { tap() },
                    onLongPress = longPress?.let { cb -> { cb() } },
                )
            }.background(
                if (pressed) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                RoundedCornerShape(playerDim(R.dimen.sdk_player_ui_vs_5)),
            ).padding(horizontal = playerDim(R.dimen.sdk_player_ui_vs_10), vertical = playerDim(R.dimen.sdk_player_ui_vs_5))
    Text(
        text = text,
        color = textColor,
        fontSize = playerTextSize(textSizeId),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontWeight = if (pressed) FontWeight.Bold else FontWeight.Medium,
        modifier = buttonModifier,
    )
}

@Composable
internal fun PlayerHitTarget(
    modifier: Modifier,
    testTag: String?,
    contentDescription: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .then(if (testTag == null) Modifier else Modifier.testTag(testTag))
            .semantics { this.contentDescription = contentDescription }
            .playerPressEffect(onTap = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
