package com.miniocean404.sdkdemo.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.editor.ui.MediaEditor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicReference

class EditorTest {
    @get:Rule
    val ui = createAndroidComposeRule<MediaActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val result = AtomicReference<Uri>()
    private lateinit var input: File

    @After
    fun cleanUp() {
        if (::input.isInitialized && input.exists()) check(input.delete())
        result.get()?.takeIf { it.authority == context.packageName + ".sdk.editor" }?.let {
            check(context.contentResolver.delete(it, null, null) == 1)
        }
    }

    @Test
    fun annotateAndRotatePhotoWithoutChangingOriginal() {
        input = File.createTempFile("photo", ".png", context.cacheDir)
        val image = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(Color.rgb(28, 64, 88))
        canvas.drawCircle(270f, 480f, 184f, Paint().apply { color = Color.rgb(255, 207, 128) })
        input.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        val original = input.readBytes()
        open(video = false)
        click("editor_pen")
        ui.onNodeWithTag("editor_canvas").performTouchInput {
            swipe(Offset(width * .3f, centerY), Offset(width * .7f, centerY))
        }
        click("editor_undo")
        click("editor_redo")
        screenshot("pen")
        click("editor_crop")
        click("editor_rotate")
        screenshot("crop")
        click("editor_panel_done")
        click("editor_done")
        val exported = awaitResult()
        val bitmap = context.contentResolver.openInputStream(exported)!!.use { BitmapFactory.decodeStream(it)!! }
        assertEquals(960, bitmap.width)
        assertEquals(540, bitmap.height)
        val stroke = bitmap.getPixel(480, 270)
        assertTrue("红色笔迹未导出", Color.red(stroke) > 160 && Color.green(stroke) < 145)
        assertTrue(original.contentEquals(input.readBytes()))
    }

    @Test
    fun trimMovieAndInspectExportedDuration() {
        input = File.createTempFile("movie", ".mp4", context.cacheDir)
        instrumentation.context.assets.open("player-test-pattern.mp4").use { stream ->
            input.outputStream().use { stream.copyTo(it) }
        }
        open(video = true)
        click("editor_music")
        waitFor("editor_music_search")
        screenshot("music")
        click("editor_panel_cancel")
        click("editor_trim")
        waitFor("editor_timeline")
        ui.onNodeWithTag("editor_timeline").performTouchInput {
            click(Offset(width * .43f, centerY))
            click(Offset(width * .56f, centerY))
        }
        screenshot("trim")
        click("editor_panel_done")
        click("editor_done")
        val movie = awaitResult()
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(context, movie)
            val duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
            assertTrue("裁剪后时长 ${duration}ms", duration in 5000L..6800L)
            assertTrue(reader.getFrameAtTime(0L) != null)
        } finally {
            reader.release()
        }
    }

    private fun open(video: Boolean) {
        ui.runOnUiThread {
            ui.activity.setContent {
                MaterialTheme {
                    MediaEditor(Uri.fromFile(input), video, { error("意外取消") }, result::set)
                }
            }
        }
        waitFor("editor_canvas")
    }

    private fun awaitResult(): Uri {
        ui.waitUntil(30_000) { result.get() != null }
        return result.get().also { assertNotEquals(Uri.fromFile(input), it) }
    }

    private fun screenshot(name: String) {
        ui.waitForIdle()
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(context.filesDir, "editor-$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        image.recycle()
    }

    private fun waitFor(tag: String) {
        ui.waitUntil(8_000) { ui.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size == 1 }
    }

    private fun click(tag: String) {
        waitFor(tag)
        ui.onNodeWithTag(tag).performClick()
    }
}
