package com.miniocean404.sdk.components.mini.herospotlight

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class HeroSpotlightHeightTest {
    @Test
    fun `short screen uses the minimum height`() {
        assertEquals(360.dp, heroSpotlightHeight(400))
    }

    @Test
    fun `tall screen uses the maximum height`() {
        assertEquals(560.dp, heroSpotlightHeight(2000))
    }

    @Test
    fun `typical phone uses fifty eight percent of the screen`() {
        assertEquals((800 * 0.58f).dp, heroSpotlightHeight(800))
    }
}
