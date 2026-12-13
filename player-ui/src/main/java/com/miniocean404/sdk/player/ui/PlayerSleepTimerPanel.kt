package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.PlaybackSleepTimer
import com.miniocean404.sdk.player.SleepChoice
import java.util.Locale
import kotlin.math.abs

private val TimerWheelHeight = 208.dp
private val TimerWheelRowHeight = 34.dp

@Composable
internal fun sleepChoiceLabel(choice: SleepChoice): String =
    when (choice) {
        SleepChoice.Off -> stringResource(R.string.sdk_player_ui_player_sleep_off)
        SleepChoice.CurrentEpisode -> stringResource(R.string.sdk_player_ui_player_sleep_episode)
        is SleepChoice.Duration -> String.format(Locale.ROOT, "%02d:00", choice.minutes)
    }

@Composable
internal fun PlayerSleepTimerPanel(
    timer: PlaybackSleepTimer,
    slideFromEnd: Boolean,
    onBack: () -> Unit,
) {
    val current by timer.choice.collectAsState()
    var custom by rememberSaveable { mutableStateOf(false) }
    if (custom) {
        CustomSleepTimer((current as? SleepChoice.Duration)?.minutes ?: 1, slideFromEnd, { custom = false }) {
            timer.select(SleepChoice.Duration(it))
            onBack()
        }
        return
    }
    PlayerSettingsDrawer(R.string.sdk_player_ui_player_sleep_title, "playerTimerPanel", slideFromEnd, onBack, null, null, null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val presets = listOf(SleepChoice.Off, SleepChoice.CurrentEpisode, SleepChoice.Duration(30), SleepChoice.Duration(60))
            val tags = listOf("Off", "Episode", "30", "60")
            presets.forEachIndexed { index, option ->
                TimerOption(
                    label = sleepChoiceLabel(option),
                    tag = "playerTimer" + tags[index],
                    selected = option == current,
                    fontWeight = if (option is SleepChoice.Duration) FontWeight.Medium else FontWeight.Normal,
                    trailingIcon = null,
                ) {
                    timer.select(option)
                    onBack()
                }
            }
            TimerOption(
                label = stringResource(R.string.sdk_player_ui_player_sleep_custom),
                tag = "playerTimerCustom",
                selected = current !in presets,
                fontWeight = FontWeight.Normal,
                trailingIcon = Icons.Filled.ChevronRight,
            ) {
                custom = true
            }
        }
    }
}

@Composable
private fun TimerOption(
    label: String,
    tag: String,
    selected: Boolean,
    fontWeight: FontWeight,
    trailingIcon: ImageVector?,
    onClick: () -> Unit,
) {
    val color = if (selected) Color.Black else Color.White
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(if (selected) Color.White.copy(alpha = .90f) else PlayerPanelTileColor, RoundedCornerShape(8.dp))
            .testTag(tag)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = color, fontSize = 15.sp, fontWeight = fontWeight, modifier = Modifier.weight(1f))
        if (trailingIcon != null) {
            Icon(trailingIcon, null, Modifier.size(16.dp), tint = color.copy(alpha = .6f))
        }
    }
}

@Composable
private fun CustomSleepTimer(
    initial: Int,
    slideFromEnd: Boolean,
    onBack: () -> Unit,
    onDone: (Int) -> Unit,
) {
    val hours = rememberLazyListState(initial / 60)
    val minutes = rememberLazyListState(60 + initial % 60)
    val duration = hours.centerValue() * 60 + minutes.centerValue() % 60
    PlayerSettingsDrawer(
        R.string.sdk_player_ui_player_sleep_custom,
        "playerTimerCustomPanel",
        slideFromEnd,
        onBack,
        "playerTimerBack",
        null,
        null,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .background(Color.White.copy(alpha = .08f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(40.dp)
                    .background(Color.White.copy(alpha = .08f), RoundedCornerShape(8.dp)),
            )
            Row(Modifier.fillMaxWidth(if (slideFromEnd) .7f else 1f)) {
                TimerWheel(
                    hours,
                    24,
                    24,
                    stringResource(R.string.sdk_player_ui_player_sleep_hours),
                    Modifier.weight(1f),
                    "playerTimerHours",
                )
                TimerWheel(
                    minutes,
                    180,
                    60,
                    stringResource(R.string.sdk_player_ui_player_sleep_minutes),
                    Modifier.weight(1f),
                    "playerTimerMinutes",
                )
            }
        }
        val enabled = duration > 0 && !hours.isScrollInProgress && !minutes.isScrollInProgress
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(48.dp)
                .testTag("playerTimerDone")
                .clickable(enabled = enabled, role = Role.Button) { onDone(duration) },
        ) {
            Box(
                Modifier.fillMaxWidth().height(34.dp).background(PlayerPanelTileColor, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.sdk_player_ui_player_sleep_done),
                    color = Color.White.copy(alpha = if (enabled) 1f else .4f),
                    fontSize = 15.sp,
                )
            }
        }
    }
}

private fun LazyListState.centerValue(): Int {
    val center = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
    return layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index ?: firstVisibleItemIndex
}

@Composable
private fun TimerWheel(
    state: LazyListState,
    count: Int,
    period: Int,
    unit: String,
    modifier: Modifier,
    tag: String,
) {
    val center = state.centerValue()
    LazyColumn(
        modifier.height(TimerWheelHeight).testTag(tag),
        state = state,
        contentPadding = PaddingValues(vertical = (TimerWheelHeight - TimerWheelRowHeight) / 2),
        flingBehavior = rememberSnapFlingBehavior(state),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(count) { index ->
            Box(Modifier.height(TimerWheelRowHeight), contentAlignment = Alignment.Center) {
                val distance = abs(center - index)
                if (distance <= 2) {
                    val number = (index % period).toString().padStart(2, '0')
                    val selected = distance == 0
                    val color =
                        Color.White.copy(
                            alpha =
                                when (distance) {
                                    0 -> 1f
                                    1 -> .65f
                                    else -> .4f
                                },
                        )
                    val fontSize =
                        when (distance) {
                            0 -> 20.sp
                            1 -> 18.sp
                            else -> 16.sp
                        }
                    Row(
                        Modifier.testTag("${tag}_$number"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(number, color = color, fontSize = fontSize)
                        // 未选中行保留单位占位，让数字与选中行对齐。
                        Text(
                            unit,
                            color = if (selected) Color.White else Color.Transparent,
                            fontSize = 16.sp,
                            modifier = if (selected) Modifier else Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
    }
}
