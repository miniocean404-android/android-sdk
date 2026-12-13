package com.miniocean404.sdk.player.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.UiPlayerUtils
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.state.PlayerActions
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import kotlin.math.abs
import kotlin.math.roundToInt

private const val SEEK_MAX = 1000

private const val SEEK_STEP_MS = 10_000L

private val WideTransportSize = 50.dp

private val WideTransportOffset = 7.5.dp

private val MinTouchTargetSize = 48.dp

private val SeekTrackHeight = 4.dp

private val SeekTrackHeightActive = 7.dp

private val SeekThumbRadius = 6.dp

private val SeekThumbRadiusActive = 11.dp

// 诊断用：上一次实际绘制的进度比例，仅用于避免重复打印
private var lastDrawnProgress = Float.NaN

@Composable
internal fun PlayerBottomBar(
    state: PlayerUiState,
    actions: PlayerActions,
    wideLayout: Boolean,
    modifier: Modifier = Modifier,
) {
    val edge = if (wideLayout) 52.dp else 0.dp
    val insets =
        if (wideLayout || state.previewMode) {
            Modifier
        } else {
            Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
        }
    Column(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.5f to Color.Black.copy(alpha = 0.35f),
                    1f to Color.Black.copy(alpha = 0.7f),
                ),
            ).then(insets)
            .padding(horizontal = edge)
            .padding(top = if (wideLayout) 10.dp else 0.dp, bottom = if (wideLayout) 3.dp else 0.dp),
    ) {
        if (wideLayout) {
            WideTransportRow(state = state, actions = actions)
            WideActionRow(state = state, actions = actions)
        } else {
            CompactTransportRow(state, actions)
            if (!state.previewMode) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    WideDanmuControls(state, actions, Modifier.weight(1f))
                    DanmuRowSubtitleButton(actions)
                }
            }
        }

        if (state.showParseRow && !state.previewMode) {
            val parseList = remember(state.parseListVersion) { PlayerAppEnvHolder.get().parseOptions() }
            Row(
                Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sdk_player_ui_player_menu_parse),
                    color = Color.White,
                    fontSize = playerTextSize(R.dimen.sdk_player_ui_ts_20),
                    maxLines = 1,
                    modifier = Modifier.padding(end = playerDim(R.dimen.sdk_player_ui_vs_10)),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(playerDim(R.dimen.sdk_player_ui_vs_5))) {
                    items(parseList.size) { index ->
                        val item = parseList[index]
                        PlayerMenuButton(
                            item.name.orEmpty(),
                            onClick = { actions.onParseSelected(index) },
                            textColor = if (item.isDefault) Color(0xFF02F8E1) else Color.White,
                            textSizeId = R.dimen.sdk_player_ui_ts_20,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTransportRow(
    state: PlayerUiState,
    actions: PlayerActions,
) {
    val inline = state.previewMode
    val current = UiPlayerUtils.stringForTime(state.seekPreviewOrPosition)
    val duration = UiPlayerUtils.stringForTime(state.duration)
    val timeStyle = LocalTextStyle.current.copy(fontSize = if (inline) 12.sp else 13.sp, fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val timesWidth =
        with(density) {
            (
                measurer.measure(current, timeStyle, maxLines = 1).size.width +
                    measurer.measure(duration, timeStyle, maxLines = 1).size.width
            ).toDp()
        }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 页内的切横屏键由宿主叠在右下角，弹幕开关和它各占独立的 48 dp。
        val endActionWidth =
            if (inline) {
                MinTouchTargetSize * 2
            } else {
                (maxWidth - MinTouchTargetSize * 3 - 8.dp).coerceIn(MinTouchTargetSize, 88.dp)
            }
        val extraWidth = (maxWidth - MinTouchTargetSize * 2 - endActionWidth).coerceAtLeast(0.dp)
        val startPadding = if (inline) minOf(4.dp, extraWidth) else 0.dp
        val trackPadding = minOf(if (inline) 8.dp else 4.dp, (extraWidth - startPadding) / 2)
        val separateTimes = timesWidth + startPadding + trackPadding * 2 > extraWidth
        Column {
            if (separateTimes) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    CompactTime(current, timeStyle, "playerCurrentTime")
                    CompactTime(duration, timeStyle, "playerDuration")
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = startPadding, end = if (inline) MinTouchTargetSize else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val playing = state.playbackActive
                PlayerHitTarget(
                    Modifier.size(MinTouchTargetSize),
                    TRANSPORT_PLAY_PAUSE_TAG,
                    stringResource(if (playing) R.string.sdk_player_ui_common_pause else R.string.sdk_player_ui_common_play),
                    actions::onPlayPauseClicked,
                    null,
                ) {
                    Image(
                        painterResource(
                            if (playing) R.drawable.sdk_player_ui_player_ref_pause else R.drawable.sdk_player_ui_player_ref_play,
                        ),
                        null,
                        Modifier.size(24.dp),
                    )
                }
                if (!separateTimes) CompactTime(current, timeStyle, "playerCurrentTime")
                PlayerSeekRow(state, actions, MinTouchTargetSize, 0.dp, Modifier.weight(1f).padding(horizontal = trackPadding))
                if (!separateTimes) CompactTime(duration, timeStyle, "playerDuration")

                if (inline) {
                    DanmuToggle(state, actions, Modifier.size(MinTouchTargetSize))
                } else {
                    PlayerWideAction(
                        label = stringResource(R.string.sdk_player_ui_detail_episodes),
                        description = stringResource(R.string.sdk_player_ui_detail_episodes),
                        testTag = TRANSPORT_EPISODES_TAG,
                        modifier = Modifier.widthIn(min = MinTouchTargetSize, max = endActionWidth),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        onClick = actions::onEpisodeClicked,
                        onLongClick = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactTime(
    text: String,
    style: TextStyle,
    tag: String,
) = Text(text, Modifier.testTag(tag), color = Color.White, style = style, maxLines = 1, softWrap = false)

@Composable
private fun WideTransportRow(
    state: PlayerUiState,
    actions: PlayerActions,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WideTransportButton(
            iconRes = if (state.playbackActive) R.drawable.sdk_player_ui_player_ref_pause else R.drawable.sdk_player_ui_player_ref_play,
            contentDescription =
                stringResource(
                    if (state.playbackActive) R.string.sdk_player_ui_common_pause else R.string.sdk_player_ui_common_play,
                ),
            testTag = TRANSPORT_PLAY_PAUSE_TAG,
            onClick = actions::onPlayPauseClicked,
        )
        WideTransportButton(
            iconRes = R.drawable.sdk_player_ui_player_ref_next,
            contentDescription = stringResource(R.string.sdk_player_ui_player_next_episode),
            onClick = actions::onNextClicked,
            testTag = TRANSPORT_NEXT_TAG,
        )
        PlayerSeekRow(
            state = state,
            actions = actions,
            height = MinTouchTargetSize,
            trackOffset = WideTransportOffset,
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 6.dp, end = 11.5.dp),
        )
        Row(
            Modifier
                .widthIn(min = 96.dp)
                .offset(y = 8.dp)
                .padding(end = 10.dp)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(3.5.dp, Alignment.End),
        ) {
            val secondary = Color.White.copy(alpha = 0.50f)
            Text(
                UiPlayerUtils.stringForTime(state.seekPreviewOrPosition),
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("/", color = secondary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Text(UiPlayerUtils.stringForTime(state.duration), color = secondary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WideTransportButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
) {
    PlayerHitTarget(
        modifier = Modifier.size(WideTransportSize),
        testTag = testTag,
        contentDescription = contentDescription,
        onClick = onClick,
        onLongClick = null,
    ) {
        Image(painterResource(iconRes), null, Modifier.offset(y = WideTransportOffset).size(28.dp))
    }
}

@Composable
private fun WideActionRow(
    state: PlayerUiState,
    actions: PlayerActions,
) {
    val videoLabel = stringResource(R.string.sdk_player_ui_player_menu_video_track)
    val audioLabel = stringResource(R.string.sdk_player_ui_player_menu_audio_track)
    val quality = state.videoQuality.ifBlank { stringResource(R.string.sdk_player_ui_player_tracks_video) }
    val sound =
        when (val channels = state.audioChannelCount) {
            0 -> stringResource(R.string.sdk_player_ui_player_tracks_audio)
            1, 2 -> stringResource(R.string.sdk_player_ui_player_audio_standard)
            else -> stringResource(R.string.sdk_player_ui_player_audio_channels, channels)
        }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        WideDanmuControls(state, actions, Modifier.weight(1f))
        DanmuRowSubtitleButton(actions)
        PlayerWideAction(
            label = quality,
            description = "$videoLabel $quality",
            testTag = playerActionTag(R.drawable.sdk_player_ui_player_ic_menu_video),
            modifier = Modifier.widthIn(min = MinTouchTargetSize, max = 84.dp),
            contentPadding = PaddingValues(start = 8.dp),
            onClick = actions::onVideoTrackClicked,
            onLongClick = null,
        )
        PlayerWideAction(
            label = "· $sound",
            description = "$audioLabel $sound",
            testTag = playerActionTag(R.drawable.sdk_player_ui_player_ic_menu_audio),
            modifier = Modifier.widthIn(min = MinTouchTargetSize, max = 116.dp),
            contentPadding = PaddingValues(start = 1.dp, end = 11.dp),
            onClick = actions::onAudioTrackClicked,
            onLongClick = null,
        )
        PlayerWideAction(
            label = stringResource(R.string.sdk_player_ui_player_menu_speed),
            description = stringResource(R.string.sdk_player_ui_player_speed_title),
            testTag = OPEN_SPEED_TAG,
            modifier = Modifier.widthIn(min = 60.dp, max = 80.dp),
            contentPadding = PaddingValues(horizontal = 3.dp),
            onClick = actions::onSpeedClicked,
            onLongClick = actions::onSpeedLongClicked,
        )
        PlayerWideAction(
            label = stringResource(R.string.sdk_player_ui_detail_episodes),
            description = stringResource(R.string.sdk_player_ui_detail_episodes),
            testTag = TRANSPORT_EPISODES_TAG,
            modifier = Modifier.widthIn(min = 52.dp, max = 88.dp),
            contentPadding = PaddingValues(horizontal = 3.dp),
            onClick = actions::onEpisodeClicked,
            onLongClick = null,
        )
    }
}

@Composable
private fun DanmuToggle(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier,
) {
    val mode = if (state.danmuOpen) state.danmuMode else DanmuMode.OFF
    val description =
        stringResource(
            when (mode) {
                DanmuMode.FULL -> {
                    R.string.sdk_player_ui_danmu_mode_full
                }

                DanmuMode.SELECTED -> {
                    R.string.sdk_player_ui_danmu_mode_selected
                }

                DanmuMode.OFF -> {
                    if (state.danmuTemporarilyClosed) {
                        R.string.sdk_player_ui_player_danmu_temp_closed
                    } else {
                        R.string.sdk_player_ui_danmu_mode_off
                    }
                }
            },
        )
    val selected = mode == DanmuMode.SELECTED
    PlayerHitTarget(
        modifier =
            modifier.semantics {
                role = Role.Button
                stateDescription = description
            },
        testTag = "playerToggleDanmu",
        contentDescription = stringResource(R.string.sdk_player_ui_player_toggle_danmu),
        onClick = actions::cycleDanmuMode,
        onLongClick = actions::onDanmuSettingLongClicked,
    ) {
        val glyph =
            if (state.previewMode) {
                Modifier.offset(x = 4.dp).size(28.dp)
            } else {
                Modifier.offset(x = (-1.5).dp, y = (-2).dp).size(30.dp)
            }
        Box(glyph) {
            Image(
                painterResource(
                    if (selected) R.drawable.sdk_player_ui_player_ref_danmu_frame else R.drawable.sdk_player_ui_player_ref_danmu,
                ),
                null,
                Modifier.fillMaxSize(),
            )
            if (selected) {
                Text(
                    stringResource(R.string.sdk_player_ui_danmu_selected_glyph),
                    Modifier.align(Alignment.Center).offset(y = (-1).dp),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            val indicator =
                when (mode) {
                    DanmuMode.FULL -> PlayerControlAccent
                    DanmuMode.SELECTED -> Color(0xFFFF751D)
                    DanmuMode.OFF -> Color.DarkGray
                }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 2.dp, bottom = 3.dp)
                    .size(width = 12.dp, height = 7.dp)
                    .background(indicator, RoundedCornerShape(50)),
                contentAlignment = if (state.danmuOpen) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(Modifier.size(6.dp).background(Color.White, RoundedCornerShape(50)))
            }
        }
    }
}

@Composable
private fun DanmuToolboxButton(
    actions: PlayerActions,
    modifier: Modifier,
) {
    PlayerHitTarget(
        modifier = modifier,
        testTag = playerActionTag(R.drawable.sdk_player_ui_player_ic_menu_danmu),
        contentDescription = stringResource(R.string.sdk_player_ui_danmu_toolbox),
        onClick = actions::onDanmuSettingClicked,
        onLongClick = null,
    ) {
        Box(Modifier.offset(x = 0.5.dp, y = (-2).dp).size(30.dp)) {
            Image(painterResource(R.drawable.sdk_player_ui_player_ref_danmu), null, Modifier.fillMaxSize())
            Image(
                painterResource(R.drawable.sdk_player_ui_player_ref_danmu_settings_mark),
                null,
                Modifier.align(Alignment.BottomEnd).padding(end = 2.5.dp, bottom = 2.dp).size(10.dp),
            )
        }
    }
}

@Composable
private fun WideDanmuControls(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier,
) {
    val button = Modifier.size(width = WideTransportSize, height = MinTouchTargetSize)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        DanmuToggle(state, actions, button)
        if (state.danmuMode != DanmuMode.OFF) DanmuToolboxButton(actions, button)
        if (state.danmuOpen) {
            Spacer(Modifier.width(6.dp))
            DanmuComposerEntry(actions)
        }
    }
}

@Composable
private fun DanmuComposerEntry(actions: PlayerActions) {
    PlayerHitTarget(
        modifier = Modifier.widthIn(max = 168.dp).fillMaxWidth().height(MinTouchTargetSize),
        testTag = "playerDanmuCompose",
        contentDescription = stringResource(R.string.sdk_player_ui_danmu_composer_prompt),
        onClick = actions::onDanmuComposeClicked,
        onLongClick = null,
    ) {
        Box(
            Modifier.fillMaxWidth().height(28.dp).background(Color.White.copy(alpha = 0.30f), RoundedCornerShape(50)),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                stringResource(R.string.sdk_player_ui_danmu_composer_prompt),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 14.sp,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 13.dp),
            )
        }
    }
}

@Composable
private fun DanmuRowSubtitleButton(actions: PlayerActions) {
    PlayerHitTarget(
        modifier = Modifier.size(MinTouchTargetSize),
        testTag = playerActionTag(R.drawable.sdk_player_ui_player_ic_menu_subtitle),
        contentDescription = stringResource(R.string.sdk_player_ui_player_menu_subtitle),
        onClick = actions::onSubtitleClicked,
        onLongClick = actions::onSubtitleLongClicked,
    ) {
        Image(painterResource(R.drawable.sdk_player_ui_player_ref_subtitles), null, Modifier.size(20.dp))
    }
}

@Composable
private fun PlayerWideAction(
    label: String,
    description: String,
    testTag: String,
    modifier: Modifier,
    contentPadding: PaddingValues,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    PlayerHitTarget(
        modifier = modifier.heightIn(min = MinTouchTargetSize).semantics(mergeDescendants = true) {},
        testTag = testTag,
        contentDescription = description,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.offset(y = (-1.5).dp).padding(contentPadding),
        )
    }
}

internal const val OVERLAY_PILL_ALPHA = 0.2f

internal const val TRANSPORT_PLAY_PAUSE_TAG = "playerTransportPlayPause"

internal const val TRANSPORT_EPISODES_TAG = "playerTransportEpisodes"

internal const val TRANSPORT_PREV_TAG = "playerTransportPrev"

internal const val TRANSPORT_NEXT_TAG = "playerTransportNext"

internal const val OPEN_SPEED_TAG = "playerOpenSpeed"

@Composable
private fun PlayerSeekRow(
    state: PlayerUiState,
    actions: PlayerActions,
    height: Dp,
    trackOffset: Dp,
    modifier: Modifier,
) {
    var scrubbingByTouch by remember(state, actions) { mutableStateOf(false) }
    val thumbActive = state.dragging
    val duration = state.duration
    val seekEnabled = duration > 0 && state.canChangePosition && !state.locked && state.controlsVisible
    val progressLabel = stringResource(R.string.sdk_player_ui_music_progress)
    val density = LocalDensity.current
    val thumbRadiusDp =
        animateFloatAsState(
            targetValue =
                when {
                    thumbActive -> SeekThumbRadiusActive.value
                    state.previewMode -> 5f
                    else -> SeekThumbRadius.value
                },
            animationSpec =
                tween(
                    durationMillis = if (thumbActive) PLAYER_IN_MS else PLAYER_OUT_MS,
                    easing = if (thumbActive) PLAYER_ENTER_EASING else PLAYER_EXIT_EASING,
                ),
            label = "seekThumbRadius",
        ).value
    val thumbRadiusPx = with(density) { thumbRadiusDp.dp.toPx() }

    val seekModifier =
        modifier
            .testTag("playerSeekBar")
            .height(height)
            .semantics {
                contentDescription = progressLabel
                if (seekEnabled) {
                    val position = state.seekPreviewOrPosition.coerceIn(0, duration)
                    val progress = position.toFloat() / duration * SEEK_MAX
                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..SEEK_MAX.toFloat())
                    stateDescription = UiPlayerUtils.stringForTime(position) + " / " + UiPlayerUtils.stringForTime(duration)
                    setProgress { value ->
                        if (!value.isFinite() || state.dragging) return@setProgress false
                        val target = value.roundToInt().coerceIn(0, SEEK_MAX)
                        if (target == progress.roundToInt()) return@setProgress false
                        val seekId = actions.onSeekStarted() ?: return@setProgress false
                        actions.onSeekPreview(seekId, target)
                        actions.onSeekFinished(seekId)
                        true
                    }
                } else {
                    disabled()
                }
            }.onKeyEvent { event ->
                if (!seekEnabled || state.dragging) return@onKeyEvent false
                val delta =
                    when (event.key) {
                        Key.DirectionLeft -> -SEEK_STEP_MS
                        Key.DirectionRight -> SEEK_STEP_MS
                        else -> return@onKeyEvent false
                    }
                if (event.type == KeyEventType.KeyDown) actions.onSeekRelative(delta)
                true
            }.focusable(enabled = seekEnabled)
            .pointerInput(state, actions, seekEnabled) {
                if (!seekEnabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll && !scrubbingByTouch) {
                            val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                            val dir =
                                when {
                                    delta.y != 0f -> if (delta.y > 0) 1 else -1
                                    delta.x != 0f -> if (delta.x > 0) 1 else -1
                                    else -> continue
                                }
                            actions.onSeekStep(dir)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }.pointerInput(state, actions, seekEnabled, duration) {
                if (!seekEnabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val width = size.width
                    if (width <= 0 || state.dragging) return@awaitEachGesture
                    val seekId = actions.onSeekStarted() ?: return@awaitEachGesture
                    actions.onSeekPreview(seekId, seekProgressAt(down.position.x, width))
                    scrubbingByTouch = true
                    var released = false
                    try {
                        var horizontalDrag = false
                        val slop = viewConfiguration.touchSlop
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull() ?: break
                            if (change.id != down.id || change.isConsumed || !state.dragging) break
                            if (size.width != width || state.duration != duration) break
                            if (!horizontalDrag) {
                                val dx = abs(change.position.x - down.position.x)
                                val dy = abs(change.position.y - down.position.y)
                                if (dy > maxOf(slop, dx)) break
                                horizontalDrag = dx > slop
                            }
                            actions.onSeekPreview(seekId, seekProgressAt(change.position.x, width))
                            if (horizontalDrag || !change.pressed) change.consume()
                            if (!change.pressed) {
                                released = true
                                break
                            }
                        }
                    } finally {
                        scrubbingByTouch = false
                        if (released) {
                            actions.onSeekFinished(seekId)
                        } else {
                            actions.onSeekCancelled(seekId)
                        }
                    }
                }
            }

    Canvas(seekModifier) {
        val played = if (duration > 0) state.seekPreviewOrPosition.coerceIn(0, duration).toFloat() / duration else 0f
        val progress = played * SEEK_MAX
        if (!state.dragging && lastDrawnProgress != progress) {
            lastDrawnProgress = progress
            PlayerLog.i(
                "echo-bar-draw: progress=$progress uiPosition=${state.position}" +
                    " uiDuration=${state.duration} dragging=${state.dragging}",
            )
        }
        val buffered = if (duration > 0) state.bufferedPercent.coerceIn(0, 100) / 100f else 0f
        val trackHeight =
            when {
                thumbActive -> SeekTrackHeightActive
                state.previewMode -> 3.dp
                else -> SeekTrackHeight
            }.toPx()
        val centerY = size.height / 2 + trackOffset.toPx()
        val corner = CornerRadius(trackHeight / 2)
        drawRoundRect(
            color = Color(0x30FFFFFF),
            topLeft = Offset(0f, centerY - trackHeight / 2),
            size =
                androidx.compose.ui.geometry
                    .Size(size.width, trackHeight),
            cornerRadius = corner,
        )
        if (buffered > 0f) {
            drawRoundRect(
                color = Color(0x66FFFFFF),
                topLeft = Offset(0f, centerY - trackHeight / 2),
                size =
                    androidx.compose.ui.geometry
                        .Size(size.width * buffered, trackHeight),
                cornerRadius = corner,
            )
        }
        if (played > 0f) {
            drawRoundRect(
                color = PlayerControlAccent,
                topLeft = Offset(0f, centerY - trackHeight / 2),
                size =
                    androidx.compose.ui.geometry
                        .Size(size.width * played, trackHeight),
                cornerRadius = corner,
            )
        }
        drawCircle(PlayerControlAccent, radius = thumbRadiusPx, center = Offset(size.width * played, centerY))
    }
}

private fun seekProgressAt(
    x: Float,
    width: Int,
): Int = ((x / width).coerceIn(0f, 1f) * SEEK_MAX).roundToInt()
