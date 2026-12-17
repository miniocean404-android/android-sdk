package com.miniocean404.sdk.player.ui.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w915dp-h412dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerPanelTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun sidePanelDarkensFromTheVideoTowardsTheRightEdge() {
        val (left, right) = samplePanel(slideFromEnd = true)
        assertTrue("侧栏内部应从左向右变暗，左侧 $left，右侧 $right", left.luminance() > right.luminance() + 0.02f)
    }

    @Test
    fun bottomPanelKeepsTheRequestedContainerColor() {
        val (left, right) = samplePanel(slideFromEnd = false)
        assertEquals(Color.Magenta, left)
        assertEquals(Color.Magenta, right)
    }

    private fun samplePanel(slideFromEnd: Boolean): Pair<Color, Color> {
        compose.setContent {
            Box(Modifier.size(800.dp, 280.dp).background(Color.White)) {
                PlayerPanel(
                    onDismissRequest = {},
                    modifier = Modifier.height(160.dp).testTag("panel"),
                    title = null,
                    containerColor = Color.Magenta,
                    isScrollable = false,
                    headerContent = null,
                    slideFromEnd = slideFromEnd,
                ) {}
            }
        }
        val pixels = compose.onNodeWithTag("panel").captureToImage().toPixelMap()
        val y = pixels.height / 2
        return pixels[pixels.width / 8, y] to pixels[pixels.width * 7 / 8, y]
    }
}
