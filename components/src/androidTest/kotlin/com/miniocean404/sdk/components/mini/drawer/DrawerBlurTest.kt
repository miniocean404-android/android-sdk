package com.miniocean404.sdk.components.mini.drawer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 26)
class DrawerBlurTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun downsamplingSoftensAndRestoresTheEdge() {
        val sidePx = 128
        val edgePx = sidePx / 2
        val radiusPx = mutableFloatStateOf(0f)
        compose.setContent {
            val side = with(LocalDensity.current) { sidePx.toDp() }
            Box(Modifier.fillMaxSize().background(Color.Magenta), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(side).testTag("edge").downsampledDrawerBlur { radiusPx.floatValue }) {
                    drawRect(Color.Black)
                    drawRect(Color.White, topLeft = Offset(edgePx.toFloat(), 0f))
                }
            }
        }

        val edge = compose.onNodeWithTag("edge")

        fun centerRow(): List<Color> {
            val pixels = edge.captureToImage().toPixelMap()
            return List(pixels.width) { x -> pixels[x, pixels.height / 2] }
        }
        val sharp = List(sidePx) { x -> (if (x < edgePx) Color.Black else Color.White).toArgb() }
        // Screenshot compositing can slightly change the outermost row endpoints.
        val interior = 1 until sidePx - 1
        assertEquals("初始零半径", sharp.slice(interior), centerRow().slice(interior).map { it.toArgb() })

        // 边缘恰好落在两个取样像素之间，原图的整数像素边界本身不会产生灰色。
        compose.runOnIdle { radiusPx.floatValue = 16f }
        val blurred = centerRow()
        assertEquals(Color.Black.toArgb(), blurred[sidePx / 4].toArgb())
        assertEquals(Color.White.toArgb(), blurred[3 * sidePx / 4].toArgb())
        val left = blurred[edgePx - 2]
        val right = blurred[edgePx + 1]
        assertTrue(
            "边缘应从深灰过渡到浅灰，实际为 $left、$right",
            left.red > 0.02f && left.red < right.red && right.red < 0.98f,
        )
        for (color in listOf(left, right)) {
            assertEquals(color.red, color.green, 1f / 255f)
            assertEquals(color.red, color.blue, 1f / 255f)
        }

        compose.runOnIdle { radiusPx.floatValue = 0f }
        assertEquals("恢复零半径", sharp.slice(interior), centerRow().slice(interior).map { it.toArgb() })
    }
}
