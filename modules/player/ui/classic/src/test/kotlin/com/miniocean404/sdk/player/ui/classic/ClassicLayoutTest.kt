package com.miniocean404.sdk.player.ui.classic

import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.classifyWindowSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassicLayoutTest {
    @Test
    fun inlineVideoKeepsWidescreenAspectAndLeavesSpaceForDetails() {
        assertEquals(202.5.dp, inlineHeight(classifyWindowSize(360.dp, 720.dp)))
        assertEquals(360.dp, inlineHeight(classifyWindowSize(640.dp, 900.dp)))
        assertEquals(360.dp, inlineHeight(classifyWindowSize(1200.dp, 600.dp)))
        assertEquals(195.dp, inlineHeight(classifyWindowSize(560.dp, 300.dp)))
    }
}
