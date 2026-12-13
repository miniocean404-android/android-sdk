package com.miniocean404.sdk.player.ui

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.VideoBackgroundPlayback
import com.miniocean404.sdk.player.ui.panel.LocalPlayerPanelDismissThen
import com.miniocean404.sdk.player.ui.state.ParamsChoice
import com.miniocean404.sdk.player.ui.state.ParamsSheetState
import com.miniocean404.sdk.player.ui.state.PlaybackSpeedState
import com.miniocean404.sdk.player.ui.state.PlayerActions

internal val PlayerControlAccent = Color(0xFF00BEBE)
internal val PlayerPanelTileColor = Color.White.copy(alpha = 0.15f)

internal val PlayerPanelScheme =
    darkColorScheme(
        primary = PlayerControlAccent,
        onPrimary = Color.Black,
        primaryContainer = Color(0xFF3C3C3C),
        onPrimaryContainer = PlayerControlAccent,
        surface = Color(0xFF151515),
        surfaceVariant = Color(0xFF272727),
        onSurface = Color.White,
        onSurfaceVariant = Color.White.copy(alpha = 0.72f),
        surfaceBright = Color(0xFF3C3C3C),
        outlineVariant = Color.White.copy(alpha = 0.18f),
    )

private data class PlayerMoreAction(
    @DrawableRes val iconRes: Int,
    val label: String,
    val tag: String,
    val selected: Boolean,
    val onLongClick: (() -> Unit)?,
    val onClick: () -> Unit,
)

@Composable
internal fun PlayerParamsSheet(
    sheet: ParamsSheetState,
    osdVisible: Boolean,
    slideFromEnd: Boolean,
    onDismiss: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenMisc: () -> Unit,
    onOpenShare: () -> Unit,
    onCast: (() -> Unit)?,
    onWriteDanmu: (() -> Unit)?,
    onCapture: (() -> Unit)?,
    onHoldSettingChange: (HoldGestureSetting, Boolean) -> Unit,
    actions: PlayerActions,
) {
    var backgroundPlayback by remember { mutableStateOf(VideoBackgroundPlayback.enabled) }
    var timeMarksExpanded by rememberSaveable { mutableStateOf(false) }
    var pictureExpanded by rememberSaveable { mutableStateOf(false) }
    var help by remember { mutableStateOf<HoldGestureSetting?>(null) }
    val scroll = rememberScrollState()
    val extras = actions.moreActions
    val timer = extras?.sleepTimer
    var timerOpen by rememberSaveable { mutableStateOf(false) }
    if (timerOpen && timer != null) {
        PlayerSleepTimerPanel(timer, slideFromEnd) { timerOpen = false }
        return
    }
    val activity = LocalContext.current.findActivityOrNull()
    val openHelp = help
    if (openHelp != null) {
        PlayerHoldGestureHelp(openHelp, slideFromEnd, { help = null }, onHoldSettingChange)
        return
    }
    PlayerSettingsDrawer(
        R.string.sdk_player_ui_player_more_title,
        "playerMorePanel",
        slideFromEnd,
        onDismiss,
        backTag = null,
        scrollModifier = Modifier.testTag("playerMoreScroll").verticalScroll(scroll),
        headerTrailing = null,
    ) {
        MaterialTheme(colorScheme = PlayerPanelScheme) {
            Column(
                Modifier.fillMaxWidth().testTag("player_params_sheet"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MoreActionGrid(
                    modifier = Modifier.padding(bottom = 1.5.dp),
                    actions =
                        listOfNotNull(
                            actions.mediaActions?.let {
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_player_ref_share,
                                    stringResource(R.string.sdk_player_ui_player_chrome_share),
                                    "playerMore_share",
                                    false,
                                    null,
                                    onOpenShare,
                                )
                            },
                            activity?.takeIf { it.supportsPlayerPip() }?.let {
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_player_ic_pip,
                                    stringResource(R.string.sdk_player_ui_player_system_pip),
                                    "playerMore_pip",
                                    false,
                                    null,
                                    it::enterPlayerPip,
                                )
                            },
                            onCast?.let {
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_player_ref_cast,
                                    stringResource(R.string.sdk_player_ui_common_cast),
                                    "playerMore_cast",
                                    false,
                                    null,
                                    it,
                                )
                            },
                            PlayerMoreAction(
                                R.drawable.sdk_player_ui_player_ref_danmu,
                                stringResource(R.string.sdk_player_ui_danmu_settings),
                                "playerMore_danmu",
                                false,
                                null,
                            ) {
                                actions.onDanmuSettingClicked()
                            },
                            extras?.openAudioPlayback?.let {
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_player_ic_menu_audio,
                                    stringResource(R.string.sdk_player_ui_player_audio_playback),
                                    "playerMore_audioPlayback",
                                    false,
                                    null,
                                    it,
                                )
                            },
                            PlayerMoreAction(
                                R.drawable.sdk_player_ui_player_ic_menu_subtitle,
                                stringResource(R.string.sdk_player_ui_player_menu_subtitle),
                                "playerMore_subtitle",
                                false,
                                actions::onSubtitleLongClicked,
                            ) {
                                actions.onSubtitleClicked()
                            },
                            PlayerMoreAction(
                                R.drawable.sdk_player_ui_player_ic_params_scale,
                                stringResource(R.string.sdk_player_ui_live_group_scale),
                                "playerMore_scale",
                                false,
                                null,
                            ) {
                                actions.onScaleClicked()
                            },
                            PlayerMoreAction(
                                R.drawable.sdk_player_ui_player_ic_menu_audio,
                                stringResource(R.string.sdk_player_ui_player_menu_audio_track),
                                "playerMore_audio",
                                false,
                                null,
                            ) {
                                actions.onAudioTrackClicked()
                            },
                        ),
                )
                PlayerPanelSection {
                    if (onWriteDanmu != null) {
                        PlayerDrawerRow(
                            stringResource(R.string.sdk_player_ui_danmu_composer_write),
                            null,
                            R.drawable.sdk_player_ui_player_ref_danmu,
                            Icons.Filled.ChevronRight,
                            "playerMore_writeDanmu",
                            onWriteDanmu,
                        )
                    }
                    if (timer != null) {
                        val selection by timer.choice.collectAsState()
                        PlayerDrawerRow(
                            stringResource(R.string.sdk_player_ui_player_sleep_timer),
                            sleepChoiceLabel(selection),
                            null,
                            Icons.Filled.ChevronRight,
                            "playerMore_timer",
                        ) { timerOpen = true }
                        PlayerRepeatRow(extras)
                    }
                    PlayerDrawerSwitchRow(
                        Modifier,
                        0.dp,
                        stringResource(R.string.sdk_player_ui_player_skip_marks),
                        null,
                        sheet.skipMarks,
                        "playerMore_skipMarks",
                        sheet.onSkipMarks,
                    )
                    MoreSpeedRow(sheet.speed, onOpenSpeed)
                    PlayerDrawerRow(
                        label = stringResource(R.string.sdk_player_ui_live_group_scale),
                        value = sheet.scale.options.getOrNull(sheet.scale.selected),
                        iconRes = null,
                        trailingIcon = Icons.Filled.ChevronRight,
                        testTag = "playerMore_scaleRow",
                        onClick = actions::onScaleClicked,
                    )
                    PlayerDrawerRow(
                        label = stringResource(R.string.sdk_player_ui_player_params_time),
                        value =
                            listOf(sheet.timeStartText, sheet.timeEndText)
                                .filter(String::isNotEmpty)
                                .joinToString(" / ")
                                .ifEmpty { null },
                        iconRes = null,
                        trailingIcon = if (timeMarksExpanded) Icons.Filled.ExpandLess else Icons.Filled.ChevronRight,
                        testTag = "playerParams_time",
                        onClick = { timeMarksExpanded = !timeMarksExpanded },
                    )
                    if (timeMarksExpanded) {
                        ParamsTimeGroup(sheet)
                    }
                }
                PlayerHoldGestureRows({ help = it }, onHoldSettingChange)
                PlayerPanelSection {
                    PlayerDrawerRow(
                        label = stringResource(R.string.sdk_player_ui_player_menu_picture),
                        value = null,
                        iconRes = null,
                        trailingIcon = if (pictureExpanded) Icons.Filled.ExpandLess else Icons.Filled.ChevronRight,
                        testTag = "playerParams_picture",
                        onClick = { pictureExpanded = !pictureExpanded },
                    )
                    if (pictureExpanded) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        PictureParams(sheet.picture)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    PlayerDrawerSwitchRow(
                        modifier = Modifier,
                        horizontalPadding = 0.dp,
                        label = stringResource(R.string.sdk_player_ui_player_info),
                        value = null,
                        checked = osdVisible,
                        testTag = "playerParams_showInfo",
                        onCheckedChange = { actions.onInfoOsdClicked() },
                    )
                }
                PlayerPanelSection {
                    PlayerDrawerSwitchRow(
                        modifier = Modifier,
                        horizontalPadding = 0.dp,
                        label = stringResource(R.string.sdk_player_ui_player_background_playback),
                        value = null,
                        checked = backgroundPlayback,
                        testTag = "playerMore_backgroundPlayback",
                        onCheckedChange = { enabled ->
                            VideoBackgroundPlayback.enabled = enabled
                            backgroundPlayback = enabled
                        },
                    )
                    if (onCapture != null) {
                        val dismissThen = LocalPlayerPanelDismissThen.current
                        PlayerDrawerRow(
                            stringResource(R.string.sdk_player_ui_player_chrome_capture),
                            null,
                            R.drawable.sdk_player_ui_player_ref_capture,
                            null,
                            "playerMore_capture",
                        ) {
                            dismissThen {
                                onDismiss()
                                onCapture()
                            }
                        }
                    }
                    PlayerDrawerRow(
                        stringResource(R.string.sdk_player_ui_player_misc_title),
                        null,
                        null,
                        Icons.Filled.ChevronRight,
                        "playerMore_misc",
                        onOpenMisc,
                    )
                }
                PlayerWindowBrightnessRow()
            }
        }
    }
}

@Composable
internal fun PlayerMiscSheet(
    sheet: ParamsSheetState,
    decodeChoice: ParamsChoice,
    osdVisible: Boolean,
    slideFromEnd: Boolean,
    onDismiss: () -> Unit,
    actions: PlayerActions,
) {
    PlayerSettingsDrawer(
        R.string.sdk_player_ui_player_misc_title,
        "playerMiscPanel",
        slideFromEnd,
        onDismiss,
        backTag = null,
        scrollModifier = null,
        headerTrailing = null,
    ) {
        fun closeWith(action: () -> Unit) {
            action()
            onDismiss()
        }
        val rotateLabel =
            stringResource(
                if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT) {
                    R.string.sdk_player_ui_player_rotate_landscape
                } else {
                    R.string.sdk_player_ui_player_rotate_portrait
                },
            )
        MaterialTheme(colorScheme = PlayerPanelScheme) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MoreActionGrid(
                    modifier = Modifier,
                    actions =
                        buildList {
                            add(
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_player_ic_menu_video,
                                    stringResource(R.string.sdk_player_ui_player_menu_video_track),
                                    "playerMore_video",
                                    false,
                                    null,
                                ) {
                                    actions.onVideoTrackClicked()
                                },
                            )
                            add(
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_ic_settings_about,
                                    stringResource(R.string.sdk_player_ui_player_info),
                                    "playerMore_osd",
                                    osdVisible,
                                    null,
                                ) {
                                    closeWith(actions::onInfoOsdClicked)
                                },
                            )
                            add(
                                PlayerMoreAction(R.drawable.sdk_player_ui_ic_player_rotate, rotateLabel, "playerMore_rotate", false, null) {
                                    closeWith(actions::onRotateClicked)
                                },
                            )
                            sheet.onSearchDanmu?.let { searchDanmu ->
                                add(
                                    PlayerMoreAction(
                                        R.drawable.sdk_player_ui_player_ic_menu_danmu,
                                        stringResource(R.string.sdk_player_ui_player_menu_search_danmu),
                                        "playerMore_danmuSearch",
                                        false,
                                        null,
                                    ) {
                                        searchDanmu()
                                    },
                                )
                            }
                            add(
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_player_ic_replay_10,
                                    stringResource(R.string.sdk_player_ui_player_seek_back),
                                    "playerMisc_seekBack",
                                    false,
                                    null,
                                ) {
                                    closeWith { actions.onSeekRelative(-10_000L) }
                                },
                            )
                            add(
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_player_ic_forward_10,
                                    stringResource(R.string.sdk_player_ui_player_seek_forward),
                                    "playerMisc_seekForward",
                                    false,
                                    null,
                                ) {
                                    closeWith { actions.onSeekRelative(10_000L) }
                                },
                            )
                            add(
                                PlayerMoreAction(
                                    R.drawable.sdk_player_ui_player_ic_prev,
                                    stringResource(R.string.sdk_player_ui_player_prev_episode),
                                    TRANSPORT_PREV_TAG,
                                    false,
                                    null,
                                ) {
                                    closeWith(actions::onPreClicked)
                                },
                            )
                        },
                )
                PlayerPanelSection {
                    ParamsChoiceGroup(
                        R.string.sdk_player_ui_player_params_player,
                        sheet.player,
                        R.drawable.sdk_player_ui_player_ic_params_player,
                        "playerMore_player",
                    )
                    ParamsGroupDivider()
                    ParamsChoiceGroup(
                        R.string.sdk_player_ui_settings_play_decode,
                        decodeChoice,
                        R.drawable.sdk_player_ui_player_ic_params_decode,
                        "playerMore_decode",
                    )
                }
                PlayerMiscSettings(sheet, actions)
            }
        }
    }
}

@Composable
private fun MoreActionGrid(
    modifier: Modifier,
    actions: List<PlayerMoreAction>,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns =
            when {
                maxWidth < 144.dp -> 1
                maxWidth < 224.dp -> 2
                maxWidth < 278.dp -> 3
                else -> 4
            }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            actions.chunked(columns).forEach { rowActions ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    rowActions.forEach { action ->
                        val tint = if (action.selected) MaterialTheme.colorScheme.primary else Color.White
                        PlayerHitTarget(
                            modifier = Modifier.weight(1f).heightIn(min = 62.dp),
                            testTag = action.tag,
                            contentDescription = action.label,
                            onClick = action.onClick,
                            onLongClick = action.onLongClick,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    painter = painterResource(action.iconRes),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(28.dp),
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = action.label,
                                    color = if (action.selected) tint else Color.White.copy(alpha = 0.80f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    repeat(columns - rowActions.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerPanelSection(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = PlayerPanelTileColor,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParamsChoiceGroup(
    @StringRes labelRes: Int,
    choice: ParamsChoice,
    @DrawableRes iconRes: Int?,
    testTagPrefix: String,
) {
    ParamsGroupHeader(labelRes, iconRes)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(playerDim(R.dimen.sdk_player_ui_vs_10)),
        verticalArrangement = Arrangement.spacedBy(playerDim(R.dimen.sdk_player_ui_vs_10)),
    ) {
        choice.options.forEachIndexed { index, option ->
            SheetButton(
                text = option,
                selected = index == choice.selected,
                onClick = { choice.onSelect(index) },
                contentPadding = playerDim(R.dimen.sdk_player_ui_vs_20),
                modifier = Modifier.testTag("${testTagPrefix}_$index"),
            )
        }
    }
}

@Composable
internal fun ParamsGroupHeader(
    @StringRes labelRes: Int,
    @DrawableRes iconRes: Int? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(playerDim(R.dimen.sdk_player_ui_vs_24)),
            )
            Spacer(Modifier.width(playerDim(R.dimen.sdk_player_ui_vs_10)))
        }
        Text(
            text = stringResource(labelRes),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun ParamsGroupDivider() {
    Spacer(Modifier.height(10.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun MoreSpeedRow(
    speed: PlaybackSpeedState,
    onOpenSpeed: () -> Unit,
) {
    PlayerDrawerRow(
        label = stringResource(R.string.sdk_player_ui_player_menu_speed),
        value = formatPlaybackSpeed(speed.value),
        iconRes = null,
        trailingIcon = Icons.Filled.ChevronRight,
        testTag = "playerMore_speed",
        onClick = onOpenSpeed,
    )
}

@Composable
private fun ParamsTimeGroup(sheet: ParamsSheetState) {
    PlayerDrawerRow(
        label =
            stringResource(
                if (sheet.timeStartText.isEmpty()) {
                    R.string.sdk_player_ui_player_params_set_start
                } else {
                    R.string.sdk_player_ui_player_time_start
                },
            ),
        value = sheet.timeStartText.takeIf(String::isNotEmpty),
        iconRes = R.drawable.sdk_player_ui_player_ic_params_time_start,
        trailingIcon = null,
        testTag = "playerParams_time_start",
        onClick = sheet.onSetTimeStart,
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    PlayerDrawerRow(
        label =
            stringResource(
                if (sheet.timeEndText.isEmpty()) R.string.sdk_player_ui_player_params_set_end else R.string.sdk_player_ui_player_time_end,
            ),
        value = sheet.timeEndText.takeIf(String::isNotEmpty),
        iconRes = R.drawable.sdk_player_ui_player_ic_params_time_end,
        trailingIcon = null,
        testTag = "playerParams_time_end",
        onClick = sheet.onSetTimeEnd,
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    PlayerDrawerRow(
        label = stringResource(R.string.sdk_player_ui_common_clear),
        value = null,
        iconRes = R.drawable.sdk_player_ui_ic_delete,
        trailingIcon = null,
        testTag = "playerParams_time_reset",
        onClick = sheet.onResetTime,
    )
}
