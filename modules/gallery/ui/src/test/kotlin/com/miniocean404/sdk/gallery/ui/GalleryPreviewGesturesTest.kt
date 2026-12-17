package com.miniocean404.sdk.gallery.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import com.miniocean404.sdk.gallery.GalleryCrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryPreviewGesturesTest {
    private val viewport = Size(400f, 800f)

    @Test
    fun zoomFollowsFocusAndPageRequiresEdgeAtPress() {
        val transform = PreviewTransform(viewport, viewport, cover = false)
        assertTrue(transform.canPage(1))
        transform.adjust(Offset.Zero, 2f, Offset(250f, 300f))
        assertEquals(Offset(-50f, 100f), transform.offset)
        val canPageAtPress = transform.canPage(1)
        transform.adjust(Offset(-400f, 0f), 1f, viewport.center)
        assertEquals(-200f, transform.offset.x, 0f)
        assertFalse(canPageAtPress)
        assertTrue(transform.canPage(1))
        assertFalse(transform.canPage(-1))
        assertFalse(transform.canPull())
    }

    @Test
    fun coverUsesSourceCoordinatesAndRestoresComposition() {
        val source = Size(600f, 800f)
        val transform = PreviewTransform(viewport, source, cover = true)
        assertEquals(1f / 6, transform.crop().left, 0.0001f)
        transform.adjust(Offset(-100f, 0f), 1f, viewport.center)
        assertEquals(1f, transform.crop().right, 0.0001f)
        transform.adjust(Offset.Zero, 2f, viewport.center)
        val rect = transform.crop()
        val crop = GalleryCrop(rect.left, rect.top, rect.right, rect.bottom)
        val restored = PreviewTransform(viewport, source, cover = true, crop)
        assertEquals(rect.left, restored.crop().left, 0.0001f)
        assertEquals(rect.bottom, restored.crop().bottom, 0.0001f)
    }

    @Test
    fun tallCoverPansBeforeTopEdgeAllowsDismiss() {
        val transform = PreviewTransform(viewport, Size(400f, 1200f), cover = true)
        assertFalse(transform.canPull())
        transform.adjust(Offset(0f, 300f), 1f, viewport.center)
        assertTrue(transform.canPull())
        assertEquals(0f, transform.crop().top, 0.0001f)
    }

    @Test
    fun pinchHasElasticMinimumAndNeverPansIntoEmptySpace() {
        val transform = PreviewTransform(viewport, Size(800f, 400f), cover = false)
        transform.adjust(Offset(300f, 300f), 0.1f, viewport.center)
        assertEquals(0.75f, transform.scale, 0f)
        assertEquals(Offset.Zero, transform.offset)
        transform.adjust(Offset(300f, 300f), 4f, viewport.center)
        assertEquals(Offset(300f, 0f), transform.offset)
        assertFalse(transform.canPage(1))
        assertFalse(transform.canPage(-1))
    }
}
