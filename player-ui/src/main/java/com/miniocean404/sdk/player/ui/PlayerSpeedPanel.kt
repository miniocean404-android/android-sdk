package com.miniocean404.sdk.player.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.ui.state.ParamsSheetState
import kotlin.math.roundToInt

// 保留已有普通倍速按钮的操作标识。
private val SpeedPresets = listOf(6 to 3f, 5 to 2f, 3 to 1.5f, 2 to 1.25f, 1 to 1f)
private val CustomSpeedRange = 0.25f..3f

internal fun formatPlaybackSpeed(speed: Float): String = "${speed}X"

private enum class SpeedPage(
    @StringRes val title: Int,
    val tag: String,
) {
    Playback(R.string.sdk_player_ui_player_speed_title, "playerSpeedPanel"),
    LongPress(R.string.sdk_player_ui_player_long_press_speed_title, "playerLongPressSpeedPanel"),
    CustomPlayback(R.string.sdk_player_ui_player_custom_playback_speed, "playerCustomPlaybackSpeedPanel"),
    CustomLongPress(R.string.sdk_player_ui_player_custom_long_press_speed, "playerCustomLongPressSpeedPanel"),
}

internal fun playerSpeedColumns(widthDp: Float): Int =
    when {
        widthDp < 148f -> 1
        widthDp < 220f -> 2
        else -> 3
    }

@Composable
internal fun PlayerSpeedPanel(
    sheet: ParamsSheetState,
    slideFromEnd: Boolean,
    onDismiss: () -> Unit,
    onHoldSettingChange: (HoldGestureSetting, Boolean) -> Unit,
) {
    var page by remember { mutableStateOf(SpeedPage.Playback) }
    var longPressSpeed by remember { mutableFloatStateOf(LongPressPlaybackSpeed.read()) }

    fun saveLongPressSpeed(value: Float) {
        LongPressPlaybackSpeed.save(value)
        longPressSpeed = value
    }

    var help by remember { mutableStateOf<HoldGestureSetting?>(null) }
    val scroll = rememberScrollState()
    val openHelp = help
    if (openHelp != null) {
        PlayerHoldGestureHelp(openHelp, slideFromEnd, { help = null }, onHoldSettingChange)
        return
    }
    val activePage = page
    val back =
        when (activePage) {
            SpeedPage.Playback -> onDismiss
            SpeedPage.LongPress, SpeedPage.CustomPlayback -> ({ page = SpeedPage.Playback })
            SpeedPage.CustomLongPress -> ({ page = SpeedPage.LongPress })
        }
    key(activePage) {
        PlayerSettingsDrawer(
            activePage.title,
            activePage.tag,
            slideFromEnd,
            onDismiss = back,
            backTag = if (activePage == SpeedPage.Playback) null else "playerSpeedBack",
            scrollModifier = if (activePage == SpeedPage.Playback) Modifier.verticalScroll(scroll) else null,
            headerTrailing = null,
        ) {
            MaterialTheme(colorScheme = PlayerPanelScheme) {
                when (activePage) {
                    SpeedPage.Playback -> {
                        SpeedSectionLabel(R.string.sdk_player_ui_player_speed_options)
                        Spacer(Modifier.height(10.dp))
                        SpeedOptionGrid(sheet.speed.value, "playerSpeed", sheet.speed.onSelect) {
                            page = SpeedPage.CustomPlayback
                        }
                        Spacer(Modifier.height(16.dp))
                        SpeedSectionLabel(R.string.sdk_player_ui_player_speed_other_settings)
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(PlayerPanelTileColor, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp),
                        ) {
                            PlayerDrawerRow(
                                label = stringResource(R.string.sdk_player_ui_player_long_press_speed),
                                value = formatPlaybackSpeed(longPressSpeed),
                                iconRes = null,
                                trailingIcon = Icons.Filled.ChevronRight,
                                testTag = "playerLongPressSpeed",
                                onClick = { page = SpeedPage.LongPress },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        PlayerHoldGestureRows({ help = it }, onHoldSettingChange)
                        Spacer(Modifier.height(8.dp))
                        PlayerGestureSetting()
                    }

                    SpeedPage.LongPress -> {
                        SpeedSectionLabel(R.string.sdk_player_ui_player_long_press_speed_hint)
                        Spacer(Modifier.height(10.dp))
                        SpeedOptionGrid(longPressSpeed, "playerLongPressSpeed", ::saveLongPressSpeed) {
                            page = SpeedPage.CustomLongPress
                        }
                    }

                    SpeedPage.CustomPlayback -> {
                        CustomSpeedSlider(
                            value = sheet.speed.value,
                            onValueChange = sheet.speed.onSelect,
                            onValueChangeFinished = null,
                        )
                    }

                    SpeedPage.CustomLongPress -> {
                        var preview by remember { mutableStateOf<Float?>(null) }
                        CustomSpeedSlider(
                            value = preview ?: longPressSpeed,
                            onValueChange = { preview = it },
                            onValueChangeFinished = {
                                val selected = preview ?: longPressSpeed.coerceIn(CustomSpeedRange)
                                if (selected != longPressSpeed) saveLongPressSpeed(selected)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedSectionLabel(
    @StringRes labelRes: Int,
) {
    Text(
        text = stringResource(labelRes),
        color = Color.White.copy(alpha = 0.50f),
        fontSize = 12.sp,
        lineHeight = 18.sp,
        modifier = Modifier.heightIn(min = 18.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomSpeedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)?,
) {
    val min = CustomSpeedRange.start
    val max = CustomSpeedRange.endInclusive
    val thumbValue = value.coerceIn(CustomSpeedRange)
    val slider = remember { SliderState(value = thumbValue, steps = 10, trackRange = CustomSpeedRange) }
    slider.value = thumbValue
    val colors =
        SliderDefaults.colors(
            activeTrackColor = PlayerControlAccent,
            inactiveTrackColor = Color.White.copy(alpha = 0.22f),
        )

    SpeedSectionLabel(R.string.sdk_player_ui_player_custom_speed_hint)
    Spacer(Modifier.height(5.dp))
    // 轨道上下的透明触区可与标签留白重叠，滑块仍有 48 dp 的命中高度。
    Column(verticalArrangement = Arrangement.spacedBy((-10).dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val thumbWidth = 12.dp
            val labelWidth = 68.dp.coerceAtMost(maxWidth)
            val fraction = (thumbValue - min) / (max - min)
            val thumbCenter = thumbWidth / 2 + (maxWidth - thumbWidth) * fraction
            val labelStart = (thumbCenter - labelWidth / 2).coerceIn(0.dp, maxWidth - labelWidth)
            Box(
                Modifier.offset(x = labelStart).width(labelWidth),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatPlaybackSpeed(value),
                    modifier = Modifier.testTag("playerCustomSpeedValue"),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Slider(
            state = slider,
            onValueChange = { onValueChange((it * 4).roundToInt() / 4f) },
            onValueChangeFinished = onValueChangeFinished,
            modifier = Modifier.fillMaxWidth().testTag("playerCustomSpeedSlider"),
            colors = colors,
            thumb = {
                Canvas(Modifier.size(width = 12.dp, height = 48.dp)) {
                    drawCircle(Color.White, radius = size.width / 2)
                }
            },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    modifier = Modifier.height(4.dp),
                    colors = colors,
                    drawStopIndicator = null,
                    drawTick = { _, _ -> },
                    thumbTrackGapSize = 0.dp,
                    trackInsideCornerSize = 0.dp,
                )
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (endpoint in listOf(min, max)) {
                Text(
                    text = formatPlaybackSpeed(endpoint),
                    color = Color.White.copy(alpha = 0.50f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun PlayerGestureSetting() {
    val key = PlayerUiKvKeys.GESTURE_CONTROL_DISABLED
    var enabled by remember { mutableStateOf(!GestureHelper.isControlDisabled()) }
    PlayerDrawerSwitchRow(
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(PlayerPanelTileColor),
        horizontalPadding = 12.dp,
        label = stringResource(R.string.sdk_player_ui_player_gesture_controls),
        value = null,
        checked = enabled,
        testTag = "playerGestureControl",
    ) { checked ->
        check(PlayerKv.put(key, !checked)) { "无法保存播放器手势设置" }
        enabled = checked
    }
}

@Composable
private fun SpeedOptionGrid(
    speed: Float,
    tagPrefix: String,
    onSelect: (Float) -> Unit,
    onOpenCustom: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = playerSpeedColumns(maxWidth.value / LocalDensity.current.fontScale.coerceAtLeast(1f))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (SpeedPresets + listOf(null)).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { preset ->
                        if (preset == null) {
                            SpeedTile(
                                modifier = Modifier.weight(1f),
                                label = formatPlaybackSpeed(0.5f),
                                subtitle = stringResource(R.string.sdk_player_ui_player_picture_preset_custom) + "  ›",
                                selected = SpeedPresets.none { it.second == speed },
                                tag = "${tagPrefix}Custom",
                                height = 72.dp,
                                onClick = onOpenCustom,
                            )
                        } else {
                            val (id, value) = preset
                            SpeedTile(
                                modifier = Modifier.weight(1f),
                                label = formatPlaybackSpeed(value),
                                subtitle = null,
                                selected = value == speed,
                                tag = "${tagPrefix}Option_$id",
                                height = 72.dp,
                                onClick = { onSelect(value) },
                            )
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun SpeedTile(
    modifier: Modifier,
    label: String,
    subtitle: String?,
    selected: Boolean,
    tag: String,
    height: Dp,
    onClick: () -> Unit,
) {
    val textColor = if (selected) Color.Black else Color.White
    PlayerHitTarget(
        modifier =
            modifier
                .heightIn(min = height)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) Color(0xFFE6E6E6) else PlayerPanelTileColor)
                .semantics { this.selected = selected },
        testTag = tag,
        contentDescription = if (subtitle == null) label else "$label, $subtitle",
        onClick = onClick,
        onLongClick = null,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            Text(label, color = textColor, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(subtitle, color = textColor, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}
