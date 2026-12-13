package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

@Composable
internal fun PlayerPlaybackModeMenu(
    expanded: Boolean,
    canPlayInCorner: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onPlayInCorner: () -> Unit,
) {
    val normal = stringResource(R.string.sdk_player_ui_player_display_normal)
    BoxWithConstraints {
        val showLabel = maxWidth >= 88.dp
        PlayerHitTarget(
            modifier =
                Modifier
                    .padding(start = if (showLabel) 8.dp else 0.dp)
                    .widthIn(min = TopBarActionSize)
                    .heightIn(min = TopBarActionSize),
            testTag = "playerOpenPlaybackMode",
            contentDescription = normal,
            onClick = { onExpandedChange(!expanded) },
            onLongClick = null,
        ) {
            Row(
                modifier =
                    Modifier
                        .background(Color.White.copy(alpha = 0.20f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showLabel) {
                    Text(
                        normal,
                        Modifier.weight(1f, fill = false),
                        color = Color.White,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        if (expanded) {
            Box(Modifier.align(Alignment.BottomCenter)) {
                Popup(
                    alignment = Alignment.TopCenter,
                    offset = IntOffset(0, with(LocalDensity.current) { (-2).dp.roundToPx() }),
                    onDismissRequest = { onExpandedChange(false) },
                    properties = PopupProperties(focusable = true),
                ) {
                    Column(
                        Modifier
                            .width(IntrinsicSize.Max)
                            .widthIn(min = 88.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xF52B2B2B))
                            .testTag("playerPlaybackModeMenu"),
                    ) {
                        PlaybackModeOption(
                            normal,
                            "playerPlaybackModeNormal",
                            active = true,
                            enabled = true,
                            onClick = { onExpandedChange(false) },
                        )
                        HorizontalDivider(
                            Modifier.padding(horizontal = 10.dp),
                            thickness = 0.5.dp,
                            color = Color.White.copy(alpha = 0.12f),
                        )
                        PlaybackModeOption(
                            stringResource(R.string.sdk_player_ui_player_playback_compact),
                            "playerPlaybackModeCompact",
                            active = false,
                            enabled = canPlayInCorner,
                            onClick = {
                                onExpandedChange(false)
                                onPlayInCorner()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackModeOption(
    label: String,
    tag: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .testTag(tag)
            .semantics { selected = active }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (active) PlayerControlAccent else Color.White
        Text(label, color = color.copy(alpha = if (enabled) 1f else 0.45f), fontSize = 14.sp, lineHeight = 18.sp)
    }
}
