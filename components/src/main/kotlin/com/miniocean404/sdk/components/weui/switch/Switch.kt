// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.switch

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.weui.utils.clickableWithoutRipple

/**
 * 开关。
 *
 * @param checked 是否开启
 * @param disabled 是否禁用
 * @param onChange 状态改变
 */
@Composable
public fun WeSwitch(
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    onCheckedChange: ((checked: Boolean) -> Unit)? = null,
    enabled: Boolean = true,
    contentDescription: String? = null,
    onChange: ((checked: Boolean) -> Unit)? = null,
) {
    val offsetX by animateDpAsState(
        targetValue = if (checked) 26.dp else 2.dp,
        animationSpec = tween(durationMillis = 100),
        label = "SwitchAnimation",
    )
    val haptic = LocalHapticFeedback.current

    Box(
        modifier
            .size(50.dp, 26.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (checked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
            ).alpha(if (enabled) 1f else 0.7f)
            .semantics {
                role = Role.Switch
                if (contentDescription != null) this.contentDescription = contentDescription
            }.clickableWithoutRipple(enabled) {
                val newValue = !checked
                onChange?.invoke(newValue)
                onCheckedChange?.invoke(newValue)
                haptic.performHapticFeedback(
                    if (newValue) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                )
            },
    ) {
        Box(
            Modifier
                .offset { IntOffset(offsetX.roundToPx(), 2.dp.roundToPx()) }
                .size(22.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White),
        )
    }
}
