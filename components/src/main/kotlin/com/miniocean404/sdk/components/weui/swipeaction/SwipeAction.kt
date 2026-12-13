// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.swipeaction

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.weui.model.DragAnchor
import com.miniocean404.sdk.components.weui.theme.DangerColorLight
import com.miniocean404.sdk.components.weui.theme.PlainColor
import com.miniocean404.sdk.components.weui.theme.WarningColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

public enum class SwipeActionStyle {
    LABEL,
    ICON,
}

public enum class SwipeActionType(
    public val color: Color,
) {
    PLAIN(PlainColor),
    WARNING(WarningColor),
    DANGER(DangerColorLight),
}

public data class SwipeActionItem(
    val type: SwipeActionType? = null,
    val label: String,
    val icon: ImageVector? = null,
)

/**
 * 可滑动列表项。
 *
 * @param startOptions 左滑露出的操作
 * @param endOptions 右滑露出的操作
 * @param style 操作项样式
 * @param swipeActionState 拖动状态
 * @param onStartTap 左侧操作点击
 * @param onEndTap 右侧操作点击
 * @param height 列表项高度
 * @param content 列表项内容
 */
@Composable
public fun WeSwipeAction(
    startOptions: List<SwipeActionItem>? = null,
    endOptions: List<SwipeActionItem>? = null,
    style: SwipeActionStyle = SwipeActionStyle.LABEL,
    swipeActionState: SwipeActionState =
        rememberSwipeActionState(
            actionItemWidth = if (style == SwipeActionStyle.LABEL) 80.dp else 66.dp,
            startActionCount = startOptions?.size ?: 0,
            endActionCount = endOptions?.size ?: 0,
        ),
    onStartTap: ((index: Int) -> Unit)? = null,
    onEndTap: ((index: Int) -> Unit)? = null,
    height: Dp = 60.dp,
    content: @Composable (BoxScope.() -> Unit),
) {
    val state = swipeActionState.draggableState
    val isLabelStyle = style == SwipeActionStyle.LABEL
    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(height)
                .clipToBounds(),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .offset {
                        IntOffset(
                            x = -state.requireOffset().roundToInt(),
                            y = 0,
                        )
                    }.background(
                        color = MaterialTheme.colorScheme.onBackground,
                        shape = if (!isLabelStyle) RoundedCornerShape(8.dp) else RectangleShape,
                    ).padding(horizontal = 16.dp)
                    .anchoredDraggable(
                        state = state,
                        reverseDirection = true,
                        orientation = Orientation.Horizontal,
                    ),
            contentAlignment = Alignment.CenterStart,
        ) {
            content()
        }
        startOptions?.let { options ->
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                options.forEachIndexed { index, item ->
                    val fraction = (1f / options.size) * (index + 1)
                    ActionItem(
                        width = swipeActionState.actionItemWidth,
                        offset = {
                            IntOffset(
                                x =
                                    (
                                        (-state.requireOffset() * fraction) -
                                            swipeActionState.actionItemWidthPx
                                    ).roundToInt(),
                                y = 0,
                            )
                        },
                        isLabelStyle = isLabelStyle,
                        item = item,
                    ) {
                        onStartTap?.invoke(index)
                        coroutineScope.launch {
                            state.snapTo(DragAnchor.Center)
                        }
                    }
                }
            }
        }
        endOptions?.let { options ->
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                options.forEachIndexed { index, item ->
                    val fraction = 1f - (1f / options.size) * index
                    ActionItem(
                        width = swipeActionState.actionItemWidth,
                        offset = {
                            IntOffset(
                                x =
                                    (
                                        (-state.requireOffset() * fraction) +
                                            swipeActionState.actionItemWidthPx
                                    ).roundToInt(),
                                y = 0,
                            )
                        },
                        isLabelStyle = isLabelStyle,
                        item = item,
                    ) {
                        onEndTap?.invoke(index)
                        coroutineScope.launch {
                            state.snapTo(DragAnchor.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionItem(
    width: Dp,
    offset: () -> IntOffset,
    isLabelStyle: Boolean,
    item: SwipeActionItem,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .width(width)
                .fillMaxHeight()
                .offset { offset() }
                .then(
                    if (isLabelStyle && item.type != null) {
                        Modifier
                            .background(item.type.color)
                            .clickable(onClick = onClick)
                    } else {
                        Modifier
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (isLabelStyle || item.icon == null) {
            Text(text = item.label, color = Color.White)
        } else {
            Box(
                modifier =
                    Modifier
                        .size(45.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onBackground)
                        .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
public fun rememberSwipeActionState(
    initialValue: DragAnchor = DragAnchor.Center,
    actionItemWidth: Dp = 80.dp,
    startActionCount: Int = 0,
    endActionCount: Int = 0,
): SwipeActionState {
    val density = LocalDensity.current
    val actionItemWidthPx = with(density) { actionItemWidth.toPx() }
    val startActionWidthPx = with(density) { (actionItemWidth * startActionCount).toPx() }
    val endActionWidthPx = with(density) { (actionItemWidth * endActionCount).toPx() }

    val anchors =
        DraggableAnchors {
            DragAnchor.Start at -startActionWidthPx
            DragAnchor.Center at 0f
            DragAnchor.End at endActionWidthPx
        }

    val state =
        remember {
            AnchoredDraggableState(
                initialValue = initialValue,
                anchors = anchors,
            )
        }

    LaunchedEffect(anchors) {
        state.updateAnchors(anchors)
    }

    return SwipeActionState(
        draggableState = state,
        actionItemWidthPx = actionItemWidthPx,
        actionItemWidth = actionItemWidth,
    )
}

public data class SwipeActionState(
    val draggableState: AnchoredDraggableState<DragAnchor>,
    val actionItemWidthPx: Float,
    val actionItemWidth: Dp,
)
