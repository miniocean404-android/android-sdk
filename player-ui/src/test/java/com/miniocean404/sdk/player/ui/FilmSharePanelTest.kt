package com.miniocean404.sdk.player.ui

import android.content.ComponentName
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.miniocean404.sdk.player.ui.state.PlayerMediaActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w915dp-h412dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FilmSharePanelTest {
    @get:Rule val compose = createComposeRule()

    @get:Rule val files = TemporaryFolder()

    @Test
    fun widePanelShowsTheExportedFrameBesideThePickerAndPinsSaveAtTheBottom() {
        val frame = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
        val poster = Bitmap.createBitmap(80, 120, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }
        val file = files.newFile("poster.png")
        file.outputStream().use { assertTrue(poster.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        val url = Uri.fromFile(file).toString()
        val film = PlayerImageShare.Film(listOf(url), url).apply { currentFrame = frame }
        var saved: Bitmap? = null
        val media = savingImages { saved = it }
        compose.setContent { FilmSharePanel(film, media, true) {} }

        fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val panel = bounds("playerSharePanel")
        val preview = bounds("playerFilmPreview")
        val source = bounds("playerShareSource0")
        val save = bounds("playerShareSaveImage")
        val disc = compose.onNodeWithTag("playerShareSaveImageDisc", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val dp = compose.density.density
        assertEquals(16 * dp, preview.left - panel.left, 2f)
        assertEquals(44 * dp, disc.width, 1f)
        assertEquals(.658f, (source.left - panel.left) / panel.width, .015f)
        assertEquals(48 * dp, source.top - panel.top, 2f)
        assertTrue(bounds("playerPanelClose").width >= 48 * dp)
        assertTrue(preview.width > panel.width * .55f && preview.right <= source.left)
        assertTrue(save.top > panel.top + panel.height * .72f)
        compose.onNodeWithTag("playerShareSaveImage").performClick()
        assertSame(frame, saved)
        val cover = bounds("playerShareSource1")
        assertTrue(cover.left >= source.right && cover.height > cover.width)
        compose.onNodeWithTag("playerShareSource1").performClick().assertIsSelected()
        compose.waitUntil(5_000) {
            compose
                .onAllNodes(hasTestTag("playerFilmPreview"))
                .fetchSemanticsNodes()
                .singleOrNull()
                ?.boundsInRoot
                ?.let { it.height > it.width } == true
        }
        assertTrue(bounds("playerFilmPreview").height > panel.height * .7f)
        compose.onNodeWithTag("playerShareSaveImage").performClick()
        assertTrue("保存应拿到海报原图", poster.sameAs(saved))
    }

    @Test
    fun screenshotOptionsAlignToThePaperAndExportTheOriginalPixels() {
        val original = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
        val capture = PlayerCapturedFrame(original, null, "影片", 7_800)
        var saved: Bitmap? = null
        compose.setContent { ScreenshotSharePanel(capture, savingImages { saved = it }, bottomSheet = false) {} }
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("playerSharePreview")).fetchSemanticsNodes().isNotEmpty() }

        fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val dp = compose.density.density
        val card = bounds("playerSharePreview")
        val option = bounds("playerShareFilmInfo")
        val track = bounds("playerShareFilmInfoTrack")
        assertEquals(card.right, track.right, 2f)
        assertEquals(27 * dp, track.width, 1f)
        assertEquals(16 * dp, track.height, 1f)
        assertTrue(option.height >= 48 * dp && option.width >= 48 * dp)
        val save = bounds("playerShareSaveImageDisc")
        assertEquals(56 * dp, save.width, 1f)
        assertTrue(save.left > card.right)
        compose.onNodeWithTag("playerShareFilmInfo").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasTestTag("playerShareSaveImage") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("playerShareSaveImage").performClick()
        assertSame(original, saved)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-port-mdpi")
    fun portraitScreenshotKeepsTargetsAndSwitchesBelowThePreview() {
        val frame = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888)
        val capture = PlayerCapturedFrame(frame, null, "竖屏影片", 0)
        compose.setContent { ScreenshotSharePanel(capture, savingImages { }, bottomSheet = true) {} }
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("playerSharePreview")).fetchSemanticsNodes().isNotEmpty() }

        fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val save = bounds("playerShareSaveImage")
        assertTrue(bounds("playerSharePreview").bottom <= save.top)
        assertTrue(save.bottom <= bounds("playerShareFilmInfo").top)
    }

    private fun savingImages(save: (Bitmap) -> Unit) =
        object : PlayerMediaActions {
            override fun saveImage(bitmap: Bitmap) = save(bitmap)

            override fun shareVideo() = error("意外触发视频分享")

            override fun openFilmShare() = error("意外重复打开分享面板")

            override fun saveVideoFrame() = error("意外触发截图")

            override fun shareImage(
                bitmap: Bitmap,
                target: ComponentName?,
            ) = error("意外触发系统分享")
        }
}
