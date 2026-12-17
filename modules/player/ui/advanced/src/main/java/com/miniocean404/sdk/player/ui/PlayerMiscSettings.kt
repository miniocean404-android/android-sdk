package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.player.EpisodeRepeat
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.state.ParamsChoice
import com.miniocean404.sdk.player.ui.state.ParamsSheetState
import com.miniocean404.sdk.player.ui.state.PlayerActions
import com.miniocean404.sdk.player.ui.state.PlayerMoreActions

@Composable
internal fun PlayerRepeatRow(actions: PlayerMoreActions) {
    val current by actions.repeat.collectAsState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerDrawerLabel(stringResource(R.string.sdk_player_ui_player_more_repeat), Modifier.weight(1.4f))
        EpisodeRepeat.entries.forEach { mode ->
            val selected = mode == current
            val label =
                when (mode) {
                    EpisodeRepeat.Single -> R.string.sdk_player_ui_player_more_repeat_single
                    EpisodeRepeat.List -> R.string.sdk_player_ui_player_more_repeat_list
                    EpisodeRepeat.Off -> R.string.sdk_player_ui_player_more_repeat_off
                }
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .testTag("playerRepeat" + mode.name)
                    .selectable(selected, role = Role.RadioButton) { actions.selectRepeat(mode) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().background(PlayerPanelTileColor, CircleShape), contentAlignment = Alignment.Center) {
                    Text(stringResource(label), color = if (selected) PlayerControlAccent else Color.White)
                }
            }
        }
    }
}

@Composable
internal fun PlayerMiscSettings(
    sheet: ParamsSheetState,
    actions: PlayerActions,
) {
    var hold by remember { mutableFloatStateOf(LongPressPlaybackSpeed.read()) }
    val extended = 4..10
    PlayerPanelSection {
        ParamsChoiceGroup(
            R.string.sdk_player_ui_player_more_extended_speed,
            ParamsChoice(
                extended.map { "$it×" },
                extended.indexOfFirst { it.toFloat() == hold },
                { index ->
                    val speed = (extended.first + index).toFloat()
                    LongPressPlaybackSpeed.save(speed)
                    hold = speed
                },
            ),
            null,
            "playerMisc_holdSpeed",
        )
        PlayerDrawerRow(
            stringResource(R.string.sdk_player_ui_player_more_reset_speed),
            formatPlaybackSpeed(sheet.speed.value),
            null,
            null,
            "playerMisc_resetSpeed",
            actions::onSpeedLongClicked,
        )
        PlayerDrawerRow(
            stringResource(R.string.sdk_player_ui_player_more_clear_start),
            sheet.timeStartText,
            null,
            null,
            "playerMisc_clearStart",
            actions::onTimeStartLongClicked,
        )
        PlayerDrawerRow(
            stringResource(R.string.sdk_player_ui_player_more_clear_end),
            sheet.timeEndText,
            null,
            null,
            "playerMisc_clearEnd",
            actions::onTimeEndLongClicked,
        )
        actions.moreActions?.let { more ->
            PlayerDrawerRow(
                stringResource(R.string.sdk_player_ui_player_more_forget_tracks),
                null,
                null,
                null,
                "playerMisc_forgetTracks",
                more::forgetTracks,
            )
            val qualities = more.sourceQualities()
            if (qualities.isNotEmpty()) {
                ParamsChoiceGroup(
                    R.string.sdk_player_ui_player_source_quality,
                    ParamsChoice(qualities, -1, more::selectSourceQuality),
                    null,
                    "playerMisc_sourceQuality",
                )
            }
        }
        val activity = LocalContext.current.findActivityOrNull()
        if (activity?.supportsPlayerPip() == true) {
            PlayerDrawerRow(
                stringResource(R.string.sdk_player_ui_player_system_pip),
                null,
                R.drawable.sdk_player_ui_player_ic_pip,
                null,
                "playerMisc_pip",
                activity::enterPlayerPip,
            )
        }
        val parsers = PlayerAppEnvHolder.get().parseOptions()
        if (parsers.isNotEmpty()) {
            ParamsChoiceGroup(
                R.string.sdk_player_ui_player_menu_parse,
                ParamsChoice(
                    parsers.map { it.name.orEmpty() },
                    parsers.indexOfFirst { it.isDefault },
                    actions::onParseSelected,
                ),
                null,
                "playerMisc_parser",
            )
        }
    }
}
