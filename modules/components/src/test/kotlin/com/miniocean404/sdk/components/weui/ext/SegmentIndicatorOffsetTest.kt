package com.miniocean404.sdk.components.weui.ext

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentIndicatorOffsetTest {
    @Test
    fun `first segment starts at the leading edge`() {
        assertEquals(0.dp, segmentIndicatorOffset(0, 3, 90.dp))
    }

    @Test
    fun `middle segment starts one cell in`() {
        assertEquals(30.dp, segmentIndicatorOffset(1, 3, 90.dp))
    }

    @Test
    fun `last segment ends flush with the track`() {
        val offset = segmentIndicatorOffset(2, 3, 90.dp)
        val cell = 90.dp / 3

        assertEquals(60.dp, offset)
        assertEquals(90.dp, offset + cell)
    }
}
