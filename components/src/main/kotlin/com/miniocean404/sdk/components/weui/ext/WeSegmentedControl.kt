// Mini Tool extension on top of WeUI components (not from WeUI upstream).
package com.miniocean404.sdk.components.weui.ext

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.mini.MiniMotion
import com.miniocean404.sdk.components.mini.MiniRadius
import com.miniocean404.sdk.components.mini.MiniTheme

/**
 * 分段控件选项。
 */
@Immutable
public data class WeSegment<T>(
    val value: T,
    val label: String,
)

private val SegmentTrackHeight = 46.dp
private val SegmentPadding = 3.dp

/**
 * 选中底板的左边缘。按选项等分轨道，第 0 项贴左，最后一项贴右。
 */
internal fun segmentIndicatorOffset(
    selectedIndex: Int,
    itemCount: Int,
    trackWidth: Dp,
): Dp {
    if (itemCount <= 0) return 0.dp
    return trackWidth / itemCount * selectedIndex.coerceIn(0, itemCount - 1)
}

/**
 * 分段控件。选中底板在选项之间滑动，文字颜色同步过渡。
 *
 * @param options 可选项
 * @param selected 当前值
 * @param onSelect 选择回调
 */
@Composable
public fun <T> WeSegmentedControl(
    options: List<WeSegment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    require(options.isNotEmpty()) { "WeSegmentedControl 至少需要一个选项" }
    val selectedIndex =
        options
            .indexOfFirst { it.value == selected }
            .takeIf { it >= 0 }
            ?: 0
    val itemCount = options.size

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .height(SegmentTrackHeight)
                .clip(RoundedCornerShape(MiniRadius.md))
                .background(MiniTheme.colors.secondary)
                .border(0.5.dp, MiniTheme.colors.border, RoundedCornerShape(MiniRadius.md))
                .padding(SegmentPadding),
    ) {
        val itemWidth = maxWidth / itemCount
        val indicatorOffset by animateDpAsState(
            targetValue = segmentIndicatorOffset(selectedIndex, itemCount, maxWidth),
            animationSpec = tween(MiniMotion.normal),
            label = "SegmentIndicatorOffset",
        )
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(MiniRadius.sm))
                    .background(MiniTheme.colors.card),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, option ->
                val isSelected = index == selectedIndex
                val labelColor by animateColorAsState(
                    targetValue =
                        if (isSelected) {
                            MiniTheme.colors.foreground
                        } else {
                            MiniTheme.colors.mutedForeground
                        },
                    animationSpec = tween(MiniMotion.fast),
                    label = "SegmentLabelColor",
                )
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(option.value) }
                            .semantics {
                                this.selected = isSelected
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    WeText(
                        text = option.label,
                        style = MiniTheme.typography.label,
                        color = labelColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
