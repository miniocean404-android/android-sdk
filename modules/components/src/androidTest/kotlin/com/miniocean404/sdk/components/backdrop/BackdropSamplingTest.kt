package com.kyant.backdrop

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 26)
class BackdropSamplingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun foregroundSamplesTheUpdatedSourceThroughAnOpaqueSibling() {
        val source = mutableStateOf(Color.Red)
        compose.setContent {
            val backdrop = rememberLayerBackdrop()
            Box(Modifier.size(80.dp)) {
                Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(source.value))
                Box(Modifier.fillMaxSize().background(Color.White))
                Box(Modifier.fillMaxSize().testTag("glass").drawPlainBackdrop(backdrop, { RectangleShape }, {}))
            }
        }

        fun centerColor(): Color {
            val pixels = compose.onNodeWithTag("glass").captureToImage().toPixelMap()
            return pixels[pixels.width / 2, pixels.height / 2]
        }
        assertEquals(Color.Red, centerColor())
        compose.runOnIdle { source.value = Color.Blue }
        assertEquals(Color.Blue, centerColor())
    }
}
