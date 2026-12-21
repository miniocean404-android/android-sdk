package com.miniocean404.sdkdemo.media

import android.Manifest
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.qrcode.QrGenerationOptions
import com.miniocean404.sdk.qrcode.encodeQrPixels
import com.miniocean404.sdk.qrcode.scan
import com.miniocean404.sdk.qrcode.scanEngines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class MediaTest {
    @get:Rule
    val ui = createAndroidComposeRule<MediaActivity>()

    @Test
    fun waveStartsMidwayBetweenTorchAndFlip() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.CAMERA)
        click("demo_scan")
        ui.waitUntil(5_000) { ui.onAllNodes(hasTestTag("qrcode_scan_wave")).fetchSemanticsNodes().size == 1 }
        val wave = ui.onNodeWithTag("qrcode_scan_wave").fetchSemanticsNode().boundsInRoot
        val torch = ui.onNodeWithTag("qrcode_scan_torch").fetchSemanticsNode().boundsInRoot
        val flip = ui.onNodeWithTag("qrcode_scan_flip").fetchSemanticsNode().boundsInRoot
        val iconRadius = with(ui.density) { 28.dp.toPx() / 2 }
        assertEquals("Beam starts between icon centers", (torch.top + flip.top) / 2 + iconRadius, wave.top, 1f)
        val prompt = ui.onNodeWithTag("qrcode_scan_prompt").fetchSemanticsNode().boundsInRoot
        assertEquals("Beam clearance above prompt", with(ui.density) { 8.dp.toPx() }, prompt.top - wave.bottom, 1f)
    }

    @Test
    fun scannerKeepsSideTorchAndSwitchesOverlay() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.CAMERA)
        click("demo_scan")
        screenshot("scanner")
        ui.onNodeWithTag("qrcode_scan_torch").assertIsDisplayed()
        ui.onNodeWithTag("qrcode_scan_wave").assertIsDisplayed()
        ui.mainClock.advanceTimeBy(1300)
        screenshot("wave")
        click("qrcode_scan_ask")
        ui.onNodeWithTag("qrcode_scan_shutter").assertIsDisplayed()
        ui.onNodeWithTag("qrcode_scan_sparkles").assertIsDisplayed()
        ui.mainClock.advanceTimeBy(1200)
        screenshot("ask")
        val shutter = ui.onNodeWithTag("qrcode_scan_shutter").fetchSemanticsNode().boundsInRoot
        for (tag in listOf("generate", "gallery")) {
            val entry = ui.onNodeWithTag("qrcode_scan_$tag").fetchSemanticsNode().boundsInRoot
            val iconRadius = with(ui.density) { 51.dp.toPx() / 2 }
            assertEquals("Shutter and $tag", entry.top + iconRadius, shutter.center.y, 1f)
        }
        click("qrcode_scan_mode")
        ui.onNodeWithTag("qrcode_scan_shutter").assertDoesNotExist()
        ui.onNodeWithTag("qrcode_scan_torch").assertIsDisplayed()
        ui.onNodeWithTag("qrcode_scan").performTouchInput { swipeLeft() }
        ui.onNodeWithTag("qrcode_scan_sparkles").assertIsDisplayed()
        ui.onNodeWithTag("qrcode_scan").performTouchInput { swipeRight() }
        ui.onNodeWithTag("qrcode_scan_wave").assertIsDisplayed()
    }

    @Test
    @androidx.test.filters.SdkSuppress(minSdkVersion = 33)
    fun galleryBalancesFiltersAndInsetsTiles() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        for (permission in listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)) {
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, permission)
        }
        click("demo_gallery")
        ui.waitUntil(5_000) { ui.onAllNodes(hasTestTag("gallery_filter_All")).fetchSemanticsNodes().size == 1 }
        val cells =
            listOf("All", "Photos", "Videos", "Live", "Fullscreen").map {
                ui.onNodeWithTag("gallery_filter_$it").fetchSemanticsNode().boundsInRoot
            }
        assertTrue("Unequal filter widths: $cells", cells.maxOf { it.width } - cells.minOf { it.width } <= 1f)
        val bounds = ui.onNodeWithTag("gallery_picker").fetchSemanticsNode().boundsInRoot
        assertEquals(cells.first().left - bounds.left, bounds.right - cells.last().right, 1f)
    }

    @Test
    @androidx.test.filters.SdkSuppress(minSdkVersion = 33)
    fun galleryFastScrollExpandsAndRestoresPicker() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        for (permission in listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        val resolver = context.contentResolver
        val images = mutableListOf<Uri>()
        try {
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            val album = "Pictures/gallery-test-${System.nanoTime()}/"
            repeat(63) { i ->
                val values =
                    ContentValues().apply {
                        put(MediaStore.Images.Media.RELATIVE_PATH, album)
                        put(MediaStore.Images.Media.DISPLAY_NAME, "$i.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                val image = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
                images += image
                bitmap.eraseColor(Color.HSVToColor(floatArrayOf(i * 5f, 0.6f, 0.9f)))
                checkNotNull(resolver.openOutputStream(image)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                check(resolver.update(image, values, null, null) == 1)
            }
            click("demo_gallery")
            click("gallery_expand")
            click("gallery_albums")
            click("gallery_album_1")
            val grid = ui.onNodeWithTag("gallery_grid")
            val thumb = ui.onNodeWithTag("gallery_fast_scroll")
            val date = ui.onNodeWithTag("gallery_scroll_date")
            val original = grid.fetchSemanticsNode().boundsInRoot
            thumb.assertDoesNotExist()
            grid.performTouchInput {
                down(center)
                repeat(5) { moveBy(Offset(0f, -height * 0.04f), 50) }
            }
            thumb.assertIsDisplayed()
            date.assertDoesNotExist()
            grid.performTouchInput {
                advanceEventTime(200)
                up()
            }
            thumb.assertIsDisplayed()
            screenshot("gallery-scroll")
            thumb.performTouchInput {
                down(center)
                moveBy(Offset(0f, original.height * 0.3f))
            }
            date.assertIsDisplayed()
            val expanded = grid.fetchSemanticsNode().boundsInRoot
            assertTrue(expanded.top < original.top && expanded.bottom > original.bottom)
            screenshot("gallery-drag") { Color.red(it.getPixel(it.width / 3, original.top.toInt() / 4)) < 150 }
            thumb.performTouchInput { moveBy(Offset(0f, original.height)) }
            val last = ui.onNodeWithTag("gallery_media_Image_${images.first().lastPathSegment}")
            last.assertIsDisplayed()
            thumb.performTouchInput { up() }
            date.assertDoesNotExist()
            assertEquals(original, grid.fetchSemanticsNode().boundsInRoot)
            ui.onNodeWithTag("gallery_confirm").assertIsDisplayed()
            screenshot("gallery-released") { Color.red(it.getPixel(it.width / 3, original.top.toInt() / 4)) > 240 }
            ui.onNodeWithTag("gallery_media_62", useUnmergedTree = true).assertIsDisplayed()
            last.assertIsDisplayed()
            val tile = last.fetchSemanticsNode()
            assertEquals(original.bottom, tile.boundsInRoot.bottom, 1f)
            assertEquals("Bottom bar clips the last tile", tile.size.height.toFloat(), tile.boundsInRoot.height, 0f)
            ui.mainClock.advanceTimeBy(2_000)
            thumb.assertDoesNotExist()
        } finally {
            images.forEach { check(resolver.delete(it, null, null) == 1) }
        }
    }

    @Test
    fun bothEnginesLocateTwoDifferentCodes() {
        val bitmap = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val payloads = listOf("left sample", "right sample")
        payloads.forEachIndexed { index, text ->
            val code = encodeQrPixels(QrGenerationOptions(text = text))
            val image = Bitmap.createBitmap(code.argb, code.size, code.size, Bitmap.Config.ARGB_8888)
            val left = index * 512 + 64
            canvas.drawBitmap(image, null, android.graphics.Rect(left, 64, left + 384, 448), null)
        }
        assertEquals(setOf("zxing", "mlkit"), scanEngines.map { it.id }.toSet())
        for (engine in scanEngines) {
            val results = engine.scan(bitmap).codes.sortedBy { it.x }
            assertEquals(engine.id, payloads, results.map { it.text })
        }
    }

    @Test
    fun switchEnginesAndExpandGallery() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val permissions =
            if (Build.VERSION.SDK_INT >= 33) {
                listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        for (permission in permissions + Manifest.permission.CAMERA) {
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, permission)
        }
        click("demo_scan")
        ui.waitUntil(8_000) { ui.onAllNodes(hasTestTag("qrcode_scan_history")).fetchSemanticsNodes().size == 1 }
        screenshot("scanner")
        click("qrcode_scan_history")
        screenshot("engines")
        for (engine in listOf("mlkit", "zxing")) {
            val tag = "qrcode_scan_engine_$engine"
            click(tag)
            click("qrcode_scan_history_back")
            click("qrcode_scan_history")
            ui.onNodeWithTag(tag).assertIsSelected()
        }
        click("qrcode_scan_history_back")
        click("qrcode_scan_close")
        val resolver = instrumentation.targetContext.contentResolver
        val image =
            if (Build.VERSION.SDK_INT >= 29) {
                resolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "sdk-demo-${System.nanoTime()}.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    },
                )
            } else {
                null
            }
        try {
            if (image != null) {
                val qr = encodeQrPixels(QrGenerationOptions(text = "Gallery preview"))
                val bitmap = Bitmap.createBitmap(qr.argb, qr.size, qr.size, Bitmap.Config.ARGB_8888)
                checkNotNull(resolver.openOutputStream(image)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            }
            click("demo_gallery")
            if (image != null) {
                val item = "gallery_media_Image_${image.lastPathSegment}"
                ui.waitUntil(5_000) { ui.onAllNodes(hasTestTag(item)).fetchSemanticsNodes().size == 1 }
                val bounds = ui.onNodeWithTag(item).fetchSemanticsNode().boundsInRoot
                screenshot("gallery-sheet") { bitmap ->
                    (1..9).any { i ->
                        Color.red(bitmap.getPixel((bounds.left + bounds.width * i / 10).toInt(), bounds.center.y.toInt())) < 60
                    }
                }
            }
            click("gallery_expand")
            if (image != null) {
                val photo = "gallery_media_Image_${image.lastPathSegment}"
                ui.waitUntil(5_000) { ui.onAllNodes(hasTestTag(photo)).fetchSemanticsNodes().size == 1 }
                val first = ui.onNodeWithTag(photo).fetchSemanticsNode().boundsInRoot
                val bounds = ui.onNodeWithTag("gallery_picker").fetchSemanticsNode().boundsInRoot
                assertTrue("Missing gallery gutter", first.left > bounds.left)
                assertEquals("Square gallery thumbnail", first.width, first.height, 1f)
                click(photo)
                screenshot("gallery-preview")
                click("gallery_preview_back")
            }
            click("gallery_filter_Videos")
            screenshot("gallery-videos")
            click("gallery_close")
        } finally {
            if (image != null) check(resolver.delete(image, null, null) == 1)
        }
        ui.onNodeWithTag("demo_scan").assertIsDisplayed()
    }

    private fun screenshot(
        name: String,
        loaded: (Bitmap) -> Boolean = { true },
    ) {
        ui.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // CameraX 和 Coil 在 Compose 空闲后仍可能尚未交付第一帧。
        var frame: Bitmap? = null
        ui.waitUntil(8_000) {
            val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            val ready =
                when (name) {
                    "scanner" -> (2..8).count { Color.green(bitmap.getPixel(it * bitmap.width / 10, bitmap.height / 3)) > 10 } >= 3
                    "gallery-preview" -> Color.red(bitmap.getPixel(bitmap.width / 32, bitmap.height / 2)) > 200
                    else -> loaded(bitmap)
                }
            if (ready) frame = bitmap else bitmap.recycle()
            ready
        }
        val image = checkNotNull(frame)
        File(instrumentation.targetContext.filesDir, "$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun click(tag: String) {
        ui.waitUntil(5_000) { ui.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size == 1 }
        ui.onNodeWithTag(tag).performClick()
    }
}
