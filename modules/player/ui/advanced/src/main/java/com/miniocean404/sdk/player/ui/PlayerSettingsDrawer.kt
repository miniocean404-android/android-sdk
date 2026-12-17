package com.miniocean404.sdk.player.ui

import android.annotation.SuppressLint
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.ui.panel.LocalPlayerPanelDismiss
import com.miniocean404.sdk.player.ui.panel.PlayerPanel

private val DrawerRowHeight = 40.dp

// This slot configures the inner scroll container; null delegates scrolling to PlayerPanel.
@SuppressLint("ModifierParameter")
@Composable
internal fun PlayerSettingsDrawer(
    @StringRes titleRes: Int,
    tag: String,
    slideFromEnd: Boolean,
    onDismiss: () -> Unit,
    backTag: String?,
    scrollModifier: Modifier?,
    headerTrailing: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val title = stringResource(titleRes)
    val startMargin = if (slideFromEnd) 23.5.dp else 20.dp
    val endMargin = if (slideFromEnd) 24.dp else 20.dp
    PlayerPanel(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(tag).semantics { paneTitle = title },
        containerColor = Color(0xFF171717),
        isScrollable = scrollModifier == null,
        slideFromEnd = slideFromEnd,
        title = null,
        headerContent = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = startMargin, end = endMargin - 12.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (backTag != null) {
                    PlayerHitTarget(
                        modifier = Modifier.size(48.dp),
                        testTag = backTag,
                        contentDescription = stringResource(R.string.sdk_player_ui_common_back),
                        onClick = LocalPlayerPanelDismiss.current,
                        onLongClick = null,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.sdk_player_ui_player_ref_back),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                headerTrailing?.invoke()
                if (backTag == null && headerTrailing == null) {
                    PlayerHitTarget(
                        modifier = Modifier.size(48.dp),
                        testTag = "playerPanelClose",
                        contentDescription = stringResource(R.string.sdk_player_ui_player_panel_close),
                        onClick = LocalPlayerPanelDismiss.current,
                        onLongClick = null,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.sdk_player_ui_player_ic_close),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    ) {
        Column(
            modifier =
                (scrollModifier ?: Modifier)
                    .fillMaxWidth()
                    .padding(start = startMargin, end = endMargin, bottom = 20.dp),
            content = content,
        )
    }
}

@Composable
internal fun PlayerDrawerRow(
    label: String,
    value: String?,
    @DrawableRes iconRes: Int?,
    trailingIcon: ImageVector?,
    testTag: String,
    onClick: () -> Unit,
) {
    PlayerHitTarget(
        modifier = Modifier.fillMaxWidth().heightIn(min = DrawerRowHeight),
        testTag = testTag,
        contentDescription = if (value == null) label else "$label, $value",
        onClick = onClick,
        onLongClick = null,
    ) {
        PlayerDrawerRowContent(Modifier.fillMaxWidth().padding(vertical = 4.dp), label, iconRes) {
            if (value != null) {
                PlayerDrawerValue(value)
            }
            if (trailingIcon != null) {
                Box(Modifier.width(12.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.requiredSize(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayerDrawerSwitchRow(
    modifier: Modifier,
    horizontalPadding: Dp,
    label: String,
    value: String?,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    PlayerDrawerRowContent(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = DrawerRowHeight)
                .testTag(testTag)
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(horizontal = horizontalPadding, vertical = 4.dp),
        label = label,
        iconRes = null,
    ) {
        if (value != null) {
            PlayerDrawerValue(value)
        }
        PlayerDrawerSwitchThumb(checked)
    }
}

@Composable
internal fun PlayerDrawerSwitchThumb(checked: Boolean) {
    Box(
        Modifier
            .size(width = 36.dp, height = 20.dp)
            .background(if (checked) Color(0xFF00D0D1) else Color(0xFF3C3C3C), RoundedCornerShape(50))
            .padding(horizontal = 1.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(18.dp).background(Color.White, RoundedCornerShape(50)))
    }
}

@Composable
internal fun PlayerDrawerLabel(
    label: String,
    modifier: Modifier,
) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        modifier = modifier,
    )
}

@Composable
internal fun PlayerDrawerValue(value: String) {
    Text(
        text = value,
        color = Color.White.copy(alpha = 0.68f),
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )
}

@Composable
private fun PlayerDrawerRowContent(
    modifier: Modifier,
    label: String,
    @DrawableRes iconRes: Int?,
    trailingContent: @Composable () -> Unit,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        PlayerDrawerLabel(label, Modifier.weight(1f))
        trailingContent()
    }
}
