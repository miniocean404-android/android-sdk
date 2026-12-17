// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.slider

import androidx.annotation.IntRange
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 滑块。
 *
 * @param value 当前值
 * @param range 可选区间
 * @param step 步长
 * @param disabled 是否禁用
 * @param formatter 值格式化
 * @param onChangeFinished 拖动结束
 * @param onChange 值变化
 */
@Composable
public fun WeSlider(
    value: Float,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..100f,
    @IntRange(from = 0) step: Int = 1,
    disabled: Boolean = false,
    formatter: ((Float) -> String)? = null,
    onChangeFinished: (() -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    val min = range.start
    val max = range.endInclusive
    val density = LocalDensity.current
    var sliderWidth by remember { mutableIntStateOf(0) }
    var percent by remember { mutableFloatStateOf(0f) }
    var offsetX by remember { mutableStateOf(0.dp) }

    LaunchedEffect(value, sliderWidth, range) {
        percent = if (max - min > 0f) (value.coerceIn(min, max) - min) / (max - min) else 0f
        offsetX = density.run { (sliderWidth * percent).toDp() }
    }

    fun handleChange(offsetX: Float) {
        if (!disabled && sliderWidth > 0) {
            val newFraction = (offsetX / sliderWidth).coerceIn(0f, 1f)
            val newValue = newFraction * (max - min) + min
            if (step <= 1 || newValue.toInt().rem(step) == 0) {
                onChange(newValue)
            }
        }
    }

    Row(
        modifier =
            Modifier
                .height(48.dp)
                .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .onSizeChanged {
                    sliderWidth = it.width
                }.pointerInput(range, disabled) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            onChangeFinished?.invoke()
                        },
                    ) { change, _ ->
                        handleChange(change.position.x)
                    }
                }.pointerInput(range, disabled) {
                    detectTapGestures {
                        handleChange(it.x)
                        onChangeFinished?.invoke()
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.outline),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(percent)
                        .height(2.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Box(
                Modifier
                    .size(28.dp)
                    .offset { IntOffset((offsetX - 14.dp).roundToPx(), 0) }
                    .shadow(14.dp, CircleShape, spotColor = MaterialTheme.colorScheme.outline)
                    .background(Color.White, CircleShape),
            )
        }

        formatter?.let {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = it(value),
                modifier = Modifier.widthIn(min = 40.dp),
                color = MaterialTheme.colorScheme.onSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.End,
            )
        }
    }
}
