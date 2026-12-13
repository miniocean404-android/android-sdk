package com.miniocean404.sdk.player.ui.music

import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal object MusicScallopShape : Shape {
    private const val LOBES = 13
    private const val DEPTH = 0.07f
    private const val STEPS_PER_LOBE = 24

    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(cx, cy) / (1f + DEPTH)
        val total = LOBES * STEPS_PER_LOBE
        for (i in 0..total) {
            val angle = i.toFloat() / total * TWO_PI
            val r = radius * (1f + DEPTH * cos(LOBES * angle))
            val x = cx + r * cos(angle)
            val y = cy + r * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

private val TWO_PI = (2f * PI).toFloat()
