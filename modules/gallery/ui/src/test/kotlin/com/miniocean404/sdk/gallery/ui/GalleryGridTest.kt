package com.miniocean404.sdk.gallery.ui

import com.miniocean404.sdk.gallery.GalleryCrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class GalleryGridTest {
    @Test
    fun fastScrollUsesLocalMediaStoreSecondsAcrossMidnight() {
        val midnight = LocalDate.of(2024, 11, 6).atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
        assertEquals("2024年11月5日", galleryScrollDate(midnight - 1))
        assertEquals("2024年11月6日", galleryScrollDate(midnight))
        assertEquals("日期未知", galleryScrollDate(0))
    }

    @Test
    fun pinchResizesWithinThreeToFiveColumns() {
        assertEquals(4, gridColumns(4, 1.05f))
        assertEquals(3, gridColumns(4, 1.3f))
        assertEquals(3, gridColumns(3, 2f))
        assertEquals(5, gridColumns(4, 0.75f))
        assertEquals(5, gridColumns(5, 0.5f))
    }

    @Test
    fun dragDirectionUsesFirstItemAndNeverRepeats() {
        val selected = mutableListOf(5)

        fun drag(vararg path: Int) {
            val gesture = GalleryDragSelection(path.first() in selected)
            for (index in path) {
                if (!gesture.shouldChange(index, index in selected)) continue
                if (gesture.adding) selected.add(index) else selected.remove(index)
            }
        }
        drag(0, 1, 5, 9, 5, 0, 4)
        assertEquals(listOf(5, 0, 1, 9, 4), selected)
        drag(4, 5, 6, 5, 9)
        assertEquals(listOf(0, 1), selected)
        val limited = GalleryDragSelection(false)
        assertTrue(limited.shouldChange(0, false))
        assertFalse(limited.shouldChange(0, false))
    }

    @Test
    fun originalFrameNeedsNoEditedCopy() {
        assertFalse(GalleryCrop(0f, 0f, 1f, 1f).isChanged)
        assertTrue(GalleryCrop(0f, 0.05f, 1f, 0.95f).isChanged)
        assertTrue(GalleryCrop(0.2f, 0f, 0.9f, 1f).isChanged)
    }
}
