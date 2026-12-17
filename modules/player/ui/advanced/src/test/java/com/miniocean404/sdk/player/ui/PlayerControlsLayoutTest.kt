package com.miniocean404.sdk.player.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import com.miniocean404.sdk.adaptive.classifyWindowSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerControlsLayoutTest {
    @Test
    fun pauseViewportMatchesReferencePixelBounds() {
        val window = Size(2400f, 1080f)
        val layout = pauseStageLayout(window, Rect(Offset.Zero, window))
        assertEquals(IntRect(1547, 556, 2238, 944), layout.video.roundToIntRect())
        assertTrue(layout.bannerAd.bottom < layout.video.top)
        assertTrue(layout.primaryAd.right < layout.video.left)
    }

    @Test
    fun wideLayoutUsesContainerSizeAndKeepsPreviewCompact() {
        assertTrue(shouldUsePlayerWideLayout(classifyWindowSize(915.dp, 411.dp), false))
        assertFalse(shouldUsePlayerWideLayout(classifyWindowSize(915.dp, 411.dp), true))
        assertFalse(shouldUsePlayerWideLayout(classifyWindowSize(719.9.dp, 400.dp), false))
        assertTrue(shouldUsePlayerWideLayout(classifyWindowSize(720.dp, 400.dp), false))
        assertFalse(shouldUsePlayerWideLayout(classifyWindowSize(720.dp, 400.dp), true))
        assertFalse(shouldUsePlayerWideLayout(classifyWindowSize(800.dp, 800.dp), false))
        assertFalse(shouldUsePlayerWideLayout(classifyWindowSize(800.dp, 1280.dp), false))
    }

    @Test
    fun speedGridAdaptsToAvailableWidth() {
        assertEquals(3, playerSpeedColumns(360f))
        assertEquals(3, playerSpeedColumns(269f))
        assertEquals(3, playerSpeedColumns(244f))
        assertEquals(2, playerSpeedColumns(179f))
        assertEquals(1, playerSpeedColumns(138f))
    }
}
