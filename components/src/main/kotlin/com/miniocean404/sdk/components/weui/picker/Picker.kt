// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.picker

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.button.ButtonType
import com.miniocean404.sdk.components.weui.button.WeButton
import com.miniocean404.sdk.components.weui.popup.WePopup
import kotlin.math.roundToInt

/**
 * 多列滚动选择器。
 *
 * @param visible 是否显示
 * @param ranges 每列的选项
 * @param values 每列当前选中索引
 * @param title 标题
 * @param onCancel 取消事件
 * @param onColumnValueChange 单列变化
 * @param onValuesChange 确认选择
 */
@Composable
public fun WePicker(
    visible: Boolean,
    ranges: Array<List<String>>,
    values: Array<Int>,
    title: String? = null,
    onCancel: () -> Unit,
    onColumnValueChange: ((column: Int, value: Int, values: Array<Int>) -> Unit)? = null,
    onValuesChange: (Array<Int>) -> Unit,
) {
    val localValues = remember(visible) { values.copyOf() }

    WePopup(
        visible = visible,
        title = title,
        enterTransition = fadeIn(tween(150)) + slideInVertically(tween(150)) { it / 3 },
        exitTransition = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 3 },
        draggable = false,
        onClose = onCancel,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier =
                    Modifier
                        .height(280.dp)
                        .drawIndicator(
                            if (isSystemInDarkTheme()) {
                                Color(0xFF202020)
                            } else {
                                Color(0xFFF7F7F7)
                            },
                        ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ranges.forEachIndexed { index, options ->
                        ColumnItem(
                            options = options,
                            index = localValues[index],
                        ) {
                            localValues[index] = it
                            onColumnValueChange?.invoke(index, it, localValues.copyOf())
                        }
                    }
                }
                Mask()
            }

            Spacer(modifier = Modifier.height(56.dp))
            ActionBar(onCancel) {
                onValuesChange(localValues)
                onCancel()
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun RowScope.ColumnItem(
    options: List<String>,
    index: Int,
    onChange: (Int) -> Unit,
) {
    val itemHeight = 56.dp
    val verticalPadding = remember { (280.dp - itemHeight) / 2 }
    val listState = rememberLazyListState(index)
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .collect {
                onChange(it)
                if (it != index) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(vertical = verticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        flingBehavior = rememberSnapFlingBehavior(listState),
    ) {
        items(options) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(itemHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = it, color = MaterialTheme.colorScheme.onPrimary, fontSize = 17.sp)
            }
        }
    }
}

@Composable
private fun Mask() {
    @Composable
    fun ColumnScope.MaskItem(
        lightColors: List<Color>,
        darkColors: List<Color>,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(
                        Brush.verticalGradient(
                            colors = if (isSystemInDarkTheme()) darkColors else lightColors,
                        ),
                    ),
        )
    }

    Column {
        MaskItem(
            lightColors =
                listOf(
                    Color(255, 255, 255, (255 * 0.95).roundToInt()),
                    Color(255, 255, 255, (255 * 0.6).roundToInt()),
                ),
            darkColors =
                listOf(
                    Color(25, 25, 25, (25 * 0.95).roundToInt()),
                    Color(25, 25, 25, (25 * 0.6).roundToInt()),
                ),
        )
        Box(modifier = Modifier.height(56.dp))
        MaskItem(
            lightColors =
                listOf(
                    Color(255, 255, 255, (255 * 0.6).roundToInt()),
                    Color(255, 255, 255, (255 * 0.95).roundToInt()),
                ),
            darkColors =
                listOf(
                    Color(25, 25, 25, (25 * 0.6).roundToInt()),
                    Color(25, 25, 25, (25 * 0.95).roundToInt()),
                ),
        )
    }
}

@Composable
private fun Modifier.drawIndicator(color: Color): Modifier =
    drawBehind {
        drawRoundRect(
            color = color,
            topLeft = Offset(0f, size.height / 2 - 56.dp.toPx() / 2),
            size = Size(size.width, 56.dp.toPx()),
            cornerRadius = CornerRadius(6.dp.toPx()),
        )
    }

@Composable
private fun ActionBar(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Row {
        WeButton(text = "取消", type = ButtonType.PLAIN, width = 144.dp) {
            onCancel()
        }
        Spacer(modifier = Modifier.width(20.dp))
        WeButton(text = "确定", width = 144.dp) {
            onConfirm()
        }
    }
}
