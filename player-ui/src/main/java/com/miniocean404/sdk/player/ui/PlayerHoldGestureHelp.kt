package com.miniocean404.sdk.player.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun PlayerHoldGestureRows(
    onHelp: (HoldGestureSetting) -> Unit,
    onSettingChange: (HoldGestureSetting, Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HoldGestureSetting.entries.forEach { setting ->
            val title = stringResource(setting.titleRes)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(PlayerPanelTileColor)
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    PlayerDrawerLabel(title, Modifier.weight(1f, fill = false))
                    PlayerHitTarget(
                        modifier = Modifier.size(48.dp),
                        testTag = setting.tag("Help"),
                        contentDescription = stringResource(R.string.sdk_player_ui_player_hold_help_description, title),
                        onClick = { onHelp(setting) },
                        onLongClick = null,
                    ) {
                        Box(
                            Modifier.size(14.dp).border(1.dp, Color.LightGray, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("!", color = Color.LightGray, fontSize = 10.sp, lineHeight = 10.sp)
                        }
                    }
                }
                HoldSettingSwitch(setting, setting.tag("Toggle"), onSettingChange)
            }
        }
    }
}

@Composable
internal fun PlayerHoldGestureHelp(
    setting: HoldGestureSetting,
    slideFromEnd: Boolean,
    onBack: () -> Unit,
    onSettingChange: (HoldGestureSetting, Boolean) -> Unit,
) {
    val speed = formatPlaybackSpeed(remember { LongPressPlaybackSpeed.read() })
    PlayerSettingsDrawer(
        titleRes = setting.titleRes,
        tag = setting.tag("HelpPanel"),
        slideFromEnd = slideFromEnd,
        onDismiss = onBack,
        backTag = setting.tag("HelpBack"),
        scrollModifier = Modifier.testTag(setting.tag("HelpScroll")).verticalScroll(rememberScrollState()),
        headerTrailing = { HoldSettingSwitch(setting, setting.tag("HelpToggle"), onSettingChange) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (setting) {
                HoldGestureSetting.Lock -> {
                    HoldHelpCopy(R.string.sdk_player_ui_player_hold_help_lock_on)
                    HoldHelpBanner(
                        setting.tag("HelpSection_0"),
                        stringResource(R.string.sdk_player_ui_player_hold_help_lock_up, speed),
                        HoldArrow.Up,
                        Alignment.TopCenter,
                        null,
                    )
                    HoldHelpCopy(R.string.sdk_player_ui_player_hold_help_lock_off)
                    HoldHelpBanner(setting.tag("HelpSection_1"), speed, HoldArrow.Right, Alignment.TopCenter, null)
                }

                HoldGestureSetting.Rewind -> {
                    HoldHelpCopy(R.string.sdk_player_ui_player_hold_help_rewind_on)
                    HoldHelpBanner(
                        setting.tag("HelpSection_0"),
                        stringResource(R.string.sdk_player_ui_player_hold_help_rewind_left),
                        HoldArrow.Left,
                        Alignment.Center,
                        Alignment.CenterStart,
                    )
                    HoldHelpBanner(
                        setting.tag("HelpSection_1"),
                        stringResource(R.string.sdk_player_ui_player_hold_help_rewind_right),
                        HoldArrow.Right,
                        Alignment.Center,
                        Alignment.CenterEnd,
                    )
                    HoldHelpCopy(R.string.sdk_player_ui_player_hold_help_rewind_off)
                    HoldHelpBanner(
                        setting.tag("HelpSection_2"),
                        stringResource(R.string.sdk_player_ui_player_hold_help_forward_both),
                        HoldArrow.Right,
                        Alignment.Center,
                        null,
                    )
                }
            }
        }
    }
}

@Composable
private fun HoldSettingSwitch(
    setting: HoldGestureSetting,
    tag: String,
    onChange: (HoldGestureSetting, Boolean) -> Unit,
) {
    var enabled by remember(setting) { mutableStateOf(setting.read()) }
    val title = stringResource(setting.titleRes)
    Box(
        Modifier
            .size(48.dp)
            .testTag(tag)
            .semantics { contentDescription = title }
            .toggleable(value = enabled, role = Role.Switch) { checked ->
                onChange(setting, checked)
                enabled = checked
            },
        contentAlignment = Alignment.Center,
    ) {
        PlayerDrawerSwitchThumb(enabled)
    }
}

@Composable
private fun HoldHelpCopy(
    @StringRes text: Int,
) {
    Text(
        text = stringResource(text),
        color = Color.White.copy(alpha = 0.68f),
        fontSize = 12.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(top = 2.dp),
    )
}

@Composable
private fun HoldHelpBanner(
    tag: String,
    label: String,
    direction: HoldArrow,
    pillAlignment: Alignment,
    shadedHalf: Alignment?,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .testTag(tag)
            .clip(RoundedCornerShape(8.dp)),
    ) {
        HoldHelpLandscape()
        if (shadedHalf != null) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.5f)
                    .align(shadedHalf)
                    .background(Color.Black.copy(alpha = 0.28f)),
            )
        }
        Row(
            Modifier
                .align(pillAlignment)
                .padding(12.dp)
                .background(Color.Black.copy(alpha = 0.74f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (direction == HoldArrow.Up) HoldDirectionTriangles(direction, Modifier)
            Text(label, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
            if (direction != HoldArrow.Up) HoldDirectionTriangles(direction, Modifier)
        }
    }
}

@Composable
private fun HoldHelpLandscape() {
    Canvas(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF858B8C), Color(0xFFB9AA93), Color(0xFF5C5345))),
        ),
    ) {
        val w = size.width
        val h = size.height
        val distantHills =
            Path().apply {
                moveTo(0f, h * .55f)
                cubicTo(w * .22f, h * .50f, w * .31f, h * .22f, w * .49f, h * .41f)
                cubicTo(w * .69f, h * .60f, w * .83f, h * .36f, w, h * .40f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
        drawPath(distantHills, Brush.verticalGradient(listOf(Color(0xFF82908B), Color(0xFF465653))))
        val foreground =
            Path().apply {
                moveTo(0f, h * .72f)
                cubicTo(w * .28f, h * .59f, w * .53f, h * .94f, w, h * .67f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
        drawPath(foreground, Brush.verticalGradient(listOf(Color(0xFFAA986F), Color(0xFF79684F))))
    }
}

private val HoldGestureSetting.titleRes: Int
    get() =
        when (this) {
            HoldGestureSetting.Lock -> R.string.sdk_player_ui_player_hold_lock_title
            HoldGestureSetting.Rewind -> R.string.sdk_player_ui_player_hold_rewind_title
        }

private fun HoldGestureSetting.tag(suffix: String): String = "playerHold$name$suffix"
