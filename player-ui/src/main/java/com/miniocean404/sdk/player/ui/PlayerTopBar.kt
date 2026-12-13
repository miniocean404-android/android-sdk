package com.miniocean404.sdk.player.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.ui.state.PlayerActions
import com.miniocean404.sdk.player.ui.state.PlayerUiState

private val WideTopScrim =
    Brush.verticalGradient(
        0f to Color.Black.copy(alpha = 0.8f),
        0.35f to Color.Black.copy(alpha = 0.65f),
        0.68f to Color.Black.copy(alpha = 0.38f),
        1f to Color.Transparent,
    )

internal val TopBarActionSize = 48.dp

@Composable
internal fun playerActionTag(
    @DrawableRes iconRes: Int,
): String =
    "playerAction_" +
        LocalContext.current.resources
            .getResourceEntryName(iconRes)
            .removePrefix("sdk_player_ui_")

internal const val TOP_BAR_ROOT_TAG = "playerTopBarRoot"

internal const val TOP_BAR_BACK_TAG = "playerTopBarBack"

internal const val OPEN_MORE_TAG = "playerOpenMore"
internal const val OPEN_MISC_TAG = "playerOpenMisc"

@Composable
internal fun PlayerTopBar(
    state: PlayerUiState,
    actions: PlayerActions,
    wideLayout: Boolean,
    canPlayInCorner: Boolean,
    onPlayInCorner: () -> Unit,
    onCast: (() -> Unit)?,
) {
    val modeMenu: @Composable () -> Unit = {
        PlayerPlaybackModeMenu(
            expanded = state.playbackModeMenuExpanded,
            canPlayInCorner = canPlayInCorner,
            onExpandedChange = { expanded ->
                state.updatePlaybackModeMenuExpanded(expanded)
                actions.keepControlsAlive()
            },
            onPlayInCorner = onPlayInCorner,
        )
    }
    if (!wideLayout) {
        CompactPlayerTopBar(state, actions, modeMenu, onCast)
        return
    }
    val layout = playerLayoutSize()
    val edge = playerEdgePadding()
    val density = LocalDensity.current
    val topInsetPx = WindowInsets.displayCutout.getTop(density)
    var barTopPx by remember { mutableStateOf(Float.NaN) }
    val extraTop =
        if (barTopPx.isNaN()) {
            0.dp
        } else {
            with(density) { (topInsetPx - barTopPx).coerceIn(0f, topInsetPx.toFloat()).toDp() }
        }
    Box(
        Modifier
            .fillMaxWidth()
            .testTag(TOP_BAR_ROOT_TAG)
            .onGloballyPositioned {
                barTopPx = it.positionInWindow().y
            },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(76.dp)
                .background(WideTopScrim),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = edge,
                    end = edge,
                    top = 7.dp + extraTop,
                    bottom = playerDim(R.dimen.sdk_player_ui_vs_5),
                ),
        ) {
            if (state.topRightVisible) {
                WideSystemInfo(state)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.topLeftVisible) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        TopBackButton(actions)
                        Text(
                            text = state.title,
                            modifier =
                                Modifier
                                    .weight(1f, fill = false)
                                    .padding(start = 2.dp)
                                    .widthIn(max = maxOf(108.dp, layout.width * 0.118f))
                                    .offset(y = (-1).dp)
                                    .semantics { contentDescription = state.title },
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        modeMenu()
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (state.topRightVisible) WideTopBarActions(actions, onCast)
            }
        }
    }
}

@Composable
private fun CompactPlayerTopBar(
    state: PlayerUiState,
    actions: PlayerActions,
    modeMenu: @Composable () -> Unit,
    onCast: (() -> Unit)?,
) {
    val insets =
        if (state.previewMode) {
            Modifier
        } else {
            Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
        }
    Box(Modifier.fillMaxWidth().then(insets)) {
        PlayerSlideVisibility(visible = !state.previewMode || state.controlsVisible, fromTop = true) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .testTag(TOP_BAR_ROOT_TAG)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(TopBarActionSize))
                if (state.previewMode) {
                    Spacer(Modifier.weight(1f))
                } else {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.title,
                            modifier = Modifier.weight(1f, fill = false),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        modeMenu()
                    }
                }
                onCast?.let { TopCastButton(it) }
                actions.mediaActions?.let { media ->
                    val shareIcon =
                        if (state.previewMode) {
                            R.drawable.sdk_player_ui_player_portrait_share
                        } else {
                            R.drawable.sdk_player_ui_player_ref_share
                        }
                    PlayerChromeIcon(
                        shareIcon,
                        stringResource(R.string.sdk_player_ui_player_chrome_share),
                        "playerSideShare",
                        26.dp,
                        onClick = if (state.previewMode) media::openFilmShare else media::shareVideo,
                    )
                }
                TopMoreButton(actions)
            }
        }
        TopBackButton(actions)
    }
}

@Composable
private fun TopBackButton(actions: PlayerActions) {
    PlayerChromeIcon(
        R.drawable.sdk_player_ui_player_ref_back,
        stringResource(R.string.sdk_player_ui_common_back),
        TOP_BAR_BACK_TAG,
        22.dp,
        actions::onBackClicked,
    )
}

@Composable
private fun TopCastButton(onCast: () -> Unit) {
    PlayerChromeIcon(
        R.drawable.sdk_player_ui_player_ref_cast,
        stringResource(R.string.sdk_player_ui_common_cast),
        playerActionTag(R.drawable.sdk_player_ui_ic_detail_cast),
        30.dp,
        onCast,
    )
}

@Composable
private fun TopMoreButton(actions: PlayerActions) {
    PlayerChromeIcon(
        R.drawable.sdk_player_ui_player_ref_more,
        stringResource(R.string.sdk_player_ui_player_menu_more),
        OPEN_MORE_TAG,
        23.dp,
        actions::onParamsClicked,
    )
}

@Composable
private fun PlayerChromeIcon(
    @DrawableRes icon: Int,
    label: String,
    tag: String,
    iconSize: Dp,
    onClick: () -> Unit,
) {
    PlayerHitTarget(Modifier.size(TopBarActionSize), tag, label, onClick, null) {
        Image(painterResource(icon), null, Modifier.size(iconSize))
    }
}

@Composable
private fun WideTopBarActions(
    actions: PlayerActions,
    onCast: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.padding(end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val miscLabel = stringResource(R.string.sdk_player_ui_player_chrome_misc)
        PlayerHitTarget(
            modifier = Modifier.widthIn(min = 86.dp).heightIn(min = TopBarActionSize),
            testTag = OPEN_MISC_TAG,
            contentDescription = miscLabel,
            onClick = actions::onMiscClicked,
            onLongClick = null,
        ) {
            Box(
                modifier =
                    Modifier
                        .widthIn(min = 67.dp)
                        .heightIn(min = 28.dp)
                        .background(Color(0x36F7DCA0), RoundedCornerShape(50))
                        .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = miscLabel,
                    color = Color(0xFFF9DE9A),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        onCast?.let { TopCastButton(it) }
        TopMoreButton(actions)
    }
}

@Composable
private fun WideSystemInfo(state: PlayerUiState) {
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 16.dp).heightIn(min = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            state.sysTime,
            Modifier.testTag("playerSystemClock"),
            color = Color.White,
            fontSize = 14.5.sp,
            lineHeight = 17.sp,
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        val wifiConnected = state.wifiConnected
        Box(Modifier.padding(end = 7.dp).size(width = 16.dp, height = 12.dp).testTag("playerWifiStatus")) {
            Image(
                painterResource(R.drawable.sdk_player_ui_player_ref_wifi),
                contentDescription = if (wifiConnected) "Wi-Fi" else stringResource(R.string.sdk_player_ui_player_chrome_wifi_inactive),
                modifier = Modifier.fillMaxSize(),
                colorFilter = if (wifiConnected) null else ColorFilter.tint(Color.White.copy(alpha = 0.48f)),
            )
            if (!wifiConnected) {
                Canvas(Modifier.fillMaxSize()) {
                    drawLine(
                        color = Color.White,
                        start = Offset(3.dp.toPx(), 1.dp.toPx()),
                        end = Offset(size.width - 2.dp.toPx(), size.height),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        if (state.batteryPercent in 0..100) {
            Text(
                "${state.batteryPercent}%",
                Modifier.testTag("playerBatteryLevel"),
                color = Color.White,
                fontSize = 14.5.sp,
                lineHeight = 17.sp,
                maxLines = 1,
            )
            WideBatteryLevel(state.batteryPercent)
        }
    }
}

@Composable
private fun WideBatteryLevel(percent: Int) {
    Canvas(Modifier.padding(start = 6.dp).size(width = 22.5.dp, height = 11.dp)) {
        val unit = size.width / 60f
        val outline = Color.White.copy(alpha = 0.5f)
        drawRoundRect(
            color = outline,
            topLeft = Offset(unit, unit),
            size = Size(52 * unit, 26 * unit),
            cornerRadius = CornerRadius(5 * unit),
            style = Stroke(2 * unit),
        )
        drawRoundRect(outline, Offset(56 * unit, 10 * unit), Size(3 * unit, 9 * unit), CornerRadius(2 * unit))
        if (percent > 0) {
            drawRoundRect(
                Color.White,
                Offset(4 * unit, 6 * unit),
                Size(46 * unit * percent / 100f, 16 * unit),
                CornerRadius(3.5f * unit),
            )
        }
    }
}
