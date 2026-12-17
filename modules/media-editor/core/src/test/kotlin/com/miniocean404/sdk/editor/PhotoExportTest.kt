package com.miniocean404.sdk.editor

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoExportTest {
    @Test
    fun croppedOverlayRotatesClockwiseTogetherWithTheImage() {
        val photo = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val overlay = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888).apply { setPixel(2, 0, Color.RED) }
        val edit = MediaEdit(crop = CropRect(left = .25f), rotation = 90, overlay = overlay)
        val output = render(photo, edit)
        assertEquals(4, output.width)
        assertEquals(6, output.height)
        assertEquals(Color.RED, output.getPixel(3, 0))
        assertEquals(Color.BLUE, output.getPixel(0, 5))
    }
}
