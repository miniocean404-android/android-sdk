package com.miniocean404.sdk.components.mini.drawer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.isRenderEffectSupported
import kotlin.math.roundToInt

@Composable
internal fun Modifier.drawerBlur(radius: Density.() -> Float): Modifier {
    if (isRenderEffectSupported()) {
        return graphicsLayer {
            val px = radius()
            renderEffect = if (px >= 0.5f) BlurEffect(px, px, TileMode.Clamp) else null
        }
    }
    return downsampledDrawerBlur(radius)
}

/** Android 7–11 的离屏图层先缩小取样，再线性放回屏幕尺寸。 */
@Composable
internal fun Modifier.downsampledDrawerBlur(radius: Density.() -> Float): Modifier {
    val sample = rememberGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
    return drawWithContent {
        val step = radius().coerceAtLeast(1f)
        if (step == 1f || size.minDimension < 1f) {
            drawContent()
        } else {
            val width = (size.width / step).roundToInt().coerceAtLeast(1)
            val height = (size.height / step).roundToInt().coerceAtLeast(1)
            val sx = width / size.width
            val sy = height / size.height
            sample.record(IntSize(width, height)) {
                scale(sx, sy, Offset.Zero) { this@drawWithContent.drawContent() }
            }
            scale(1f / sx, 1f / sy, Offset.Zero) { drawLayer(sample) }
        }
    }
}
