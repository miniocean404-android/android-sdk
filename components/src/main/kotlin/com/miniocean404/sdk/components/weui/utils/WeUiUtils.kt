// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.utils

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * 无涟漪点击，保持 WeUI 的轻量反馈。
 *
 * @param enabled 是否可点击
 * @param onClick 点击回调
 */
public fun Modifier.clickableWithoutRipple(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier =
    composed {
        clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
    }

public fun Offset.toIntOffset(): IntOffset = IntOffset(x.roundToInt(), y.roundToInt())

/**
 * 浮点数显示：整数不保留小数，其余最多保留 [decimals] 位。
 *
 * @param decimals 最大小数位
 */
public fun Float.format(decimals: Int = 2): String =
    if (rem(1) == 0f) {
        toInt().toString()
    } else {
        "%.${decimals}f".format(this)
    }
