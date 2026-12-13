// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.progress

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.utils.format

/**
 * 仪表盘进度。
 *
 * @param percent 0 到 100 的百分比
 * @param size 直径
 * @param strokeWidth 线宽
 * @param fontSize 中心文字字号
 * @param formatter 中心文案；传 `null` 不显示
 */
@Composable
public fun WeDashboardProgress(
    percent: Float,
    size: Dp = 100.dp,
    strokeWidth: Dp = 6.dp,
    fontSize: TextUnit = 16.sp,
    formatter: ((percent: Float) -> String)? = {
        "${it.format()}%"
    },
) {
    val localPercent = percent.coerceIn(0f, 100f)
    val animatedAngle by animateFloatAsState(
        targetValue = 270 * (localPercent / 100),
        label = "DashboardProgressAnimation",
    )
    val borderColor = MaterialTheme.colorScheme.outline
    val activeColor = MaterialTheme.colorScheme.primary
    val fontColor = MaterialTheme.colorScheme.onPrimary

    Box(
        modifier = Modifier.padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            drawArc(
                color = borderColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style =
                    Stroke(
                        width = strokeWidth.toPx(),
                        cap = StrokeCap.Round,
                    ),
            )
            drawArc(
                color = activeColor,
                startAngle = 135f,
                sweepAngle = animatedAngle,
                useCenter = false,
                style =
                    Stroke(
                        width = strokeWidth.toPx(),
                        cap = StrokeCap.Round,
                    ),
            )
        }

        formatter?.also {
            Text(
                text = it(localPercent),
                color = fontColor,
                fontSize = fontSize,
            )
        }
    }
}
