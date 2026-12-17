package com.miniocean404.sdk.qrcode.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

internal fun beamOpacity(phase: Float): Float {
    val fade = minOf(phase / .5f, (1f - phase) / .2f, 1f)
    val smooth = fade * fade * (3f - 2f * fade)
    return if (phase < .5f) smooth * smooth else smooth
}

@Composable
internal fun ScanBeam(modifier: Modifier) {
    val phase by rememberInfiniteTransition(label = "scan").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "wave",
    )
    val beam = remember { Brush.horizontalGradient(listOf(Color.Transparent, Color.White, Color.Transparent)) }
    val glow = remember { radialGlow(.36f) }
    Canvas(modifier.fillMaxSize().testTag("qrcode_scan_wave")) {
        val y = size.height * phase
        val opacity = beamOpacity(phase)
        val halfWidth = size.width * .45f
        // 上半个椭圆形成随扫描线移动的光晕，底边与亮线齐平。
        clipRect(bottom = y) {
            translate(center.x, y) {
                scale(halfWidth, halfWidth * .55f, Offset.Zero) {
                    drawCircle(glow, 1f, Offset.Zero, alpha = opacity)
                }
            }
        }
        drawLine(beam, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(), alpha = opacity)
    }
}

@Composable
internal fun ScanDots() {
    Canvas(Modifier.fillMaxSize()) {
        val step = size.width / 14.4f
        val radius = 1.dp.toPx()
        val origin = center.x - 6.5f * step
        for (row in 0..(size.height / step).toInt()) {
            val y = step * (row + .5f)
            if (y >= size.height) break
            val fade = sin(PI * y / size.height).toFloat()
            val color = Color.White.copy(alpha = .025f + .36f * fade * fade)
            for (column in 0..13) {
                drawRect(color, Offset(origin + column * step - radius, y - radius), Size(radius * 2, radius * 2))
            }
        }
    }
}

private fun radialGlow(alpha: Float): Brush =
    Brush.radialGradient(listOf(Color.White.copy(alpha), Color.Transparent), center = Offset.Zero, radius = 1f)

private class Sparkle {
    val x = .12f + Random.nextFloat() * .76f
    val y = .16f + Random.nextFloat() * .5f
    val radius = 1f + Random.nextFloat() * 3.3f
    val offset = Random.nextFloat()
    val cycles = Random.nextInt(3, 8)
}

@Composable
internal fun PhotoSparkles() {
    val stars = remember { List(27) { Sparkle() } }
    val phase by rememberInfiniteTransition(label = "photo").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(8400, easing = LinearEasing)),
        label = "sparkles",
    )
    val glow = remember { radialGlow(.22f) }
    Canvas(Modifier.fillMaxSize().testTag("qrcode_scan_sparkles")) {
        stars.forEach { star ->
            val t = (phase * star.cycles + star.offset) % 1f
            if (t >= .64f) return@forEach
            val intensity = sin(PI * t / .64).toFloat().coerceIn(0f, 1f)
            val point = Offset(size.width * star.x, size.height * star.y)
            val radius = star.radius.dp.toPx() * intensity
            val halo = radius * 4
            if (halo <= 0f) return@forEach
            translate(point.x, point.y) {
                scale(halo, halo, Offset.Zero) {
                    drawCircle(glow, 1f, Offset.Zero, alpha = intensity)
                }
            }
            drawCircle(Color.White, radius, point, alpha = .84f * intensity)
        }
    }
}
