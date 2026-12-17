package com.miniocean404.sdk.components.mini.herospotlight

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroBackdropSurfaceTest {
    @Test
    fun `light surface keeps a faint tint of the seed`() {
        val surface = heroBackdropSurface(Color(0xFF1D4ED8), isDark = false)
        val hsv = colorToHsv(surface)

        assertEquals(0.96f, hsv[2], 0.02f)
        assertTrue(hsv[1] <= 0.14f)
        assertTrue(hsv[0] in 200f..250f)
    }

    @Test
    fun `dark surface drops to the dark value`() {
        val surface = heroBackdropSurface(Color(0xFFEA580C), isDark = true)
        val hsv = colorToHsv(surface)

        assertEquals(0.24f, hsv[2], 0.02f)
        assertTrue(hsv[1] <= 0.14f)
    }

    @Test
    fun `different seeds do not collapse to the same color`() {
        val red = heroBackdropSurface(Color.Red, isDark = false)
        val blue = heroBackdropSurface(Color.Blue, isDark = false)

        assertNotEquals(red, blue)
    }
}
