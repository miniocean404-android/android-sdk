package com.miniocean404.sdkdemo.playback

import android.graphics.Color
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.api.PlayerEngineType
import com.miniocean404.sdk.player.api.PlayerSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class PlaybackTest {
    @get:Rule
    val ui = createAndroidComposeRule<PlaybackActivity>()

    @Test
    fun switchRealDecoders() =
        withVideo { controller ->
            assertEquals(5, controller.engines.size)
            for (type in controller.engines + PlayerEngineType.EXO) {
                val before = controller.state.value
                Log.i("PlaybackTest", "Switching to ${type.id}")
                ui.runOnIdle { controller.switchEngine(type) }
                awaitPlayback(controller, type)
                shot("frame-${type.id}", verifyBars = true)
                assertEquals(before.speed, controller.state.value.speed, 0.01f)
                ui.runOnIdle { controller.setSpeed(1.25f) }
                assertEquals(1.25f, controller.state.value.speed)
            }
        }

    @Test
    fun switchWhilePaused() =
        withVideo { controller ->
            awaitPlayback(controller, PlayerEngineType.EXO)
            for (type in controller.engines.asReversed().dropLast(1)) {
                ui.runOnIdle {
                    controller.pause()
                    controller.switchEngine(type)
                }
                waitForState(controller, "Paused on ${type.id}") {
                    val state = controller.state.value
                    state.error?.let { throw it }
                    state.engine == type && !state.isBuffering && state.durationMs > 0
                }
                val paused = controller.state.value
                assertTrue("Unexpected autoplay on ${type.id}", !paused.playWhenReady && !paused.isPlaying)
                ui.runOnIdle { controller.play() }
                awaitPlayback(controller, type)
            }
        }

    private fun awaitPlayback(
        controller: PlayerController,
        type: PlayerEngineType,
    ) {
        waitForState(controller, "Playing on ${type.id} after seek") {
            val state = controller.state.value
            state.error?.let { throw it }
            state.engine == type && state.isPlaying && state.positionMs >= 10000 && state.videoWidth > 0
        }
        val start = controller.state.value.positionMs
        waitForState(controller, "Position advancing from $start on ${type.id}", 5000) {
            val state = controller.state.value
            state.error?.let { throw it }
            state.positionMs > start + 200
        }
    }

    private fun waitForState(
        controller: PlayerController,
        label: String,
        timeout: Long = 15000,
        condition: () -> Boolean,
    ) {
        try {
            ui.waitUntil(label, timeout, condition)
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("$label: ${controller.state.value}", error)
        }
        Log.i("PlaybackTest", "$label: ${controller.state.value}")
    }

    private fun withVideo(test: (PlayerController) -> Unit) {
        val context = ui.activity
        val file = File(context.cacheDir, "switch.mp4")
        context.assets.open("player-test-pattern.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
        val controller = ui.runOnIdle { PlayerController(context, demoEngines) }
        try {
            ui.runOnIdle {
                context.addContentView(controller.createVideoView(context), ViewGroup.LayoutParams(640, 360))
                controller.open(PlayerSource(Uri.fromFile(file).toString()), 12000)
            }
            test(controller)
        } finally {
            ui.runOnIdle { controller.release() }
            file.delete()
        }
    }

    @Test
    fun playbackModes() {
        click("demo.sample")
        ui.onNodeWithTag("portrait.video").assertIsDisplayed()
        shot("portrait")
        click("portrait.episodes")
        ui.onNodeWithTag("portrait.grid").assertIsDisplayed()
        shot("episodes")
        click("portrait.sheet.close")
        click("portrait.more")
        shot("engines")
        click("portrait.engine.IJK")
        click("portrait.more")
        click("portrait.classic")
        ui.onNodeWithTag("classicVideo").assertIsDisplayed()
        shot("classic")
        click("classicFullscreen")
        shot("fullscreen")
        click("classicFullscreen")
        ui.onNodeWithTag("demo.episode.0").assertIsDisplayed()
        click("classicPortrait")
        ui.onNodeWithTag("portrait.video").assertIsDisplayed()
    }

    @Test
    fun socialPanels() {
        click("demo.sample")
        click("portrait.comments")
        ui.onNodeWithTag("portrait.comment.input").performTextInput("Playback test")
        click("portrait.comment.send")
        click("portrait.comment.like.0")
        shot("comments")
        click("portrait.sheet.close")
        click("portrait.share")
        ui.onNodeWithTag("portrait.share.action.0").assertIsDisplayed()
        shot("share")
        click("portrait.sheet.close")
    }

    @Test
    fun fileBrowser() {
        click("demo.files")
        ui.onNodeWithTag("file_browser").assertIsDisplayed()
        shot("files")
        click("file_search")
        ui.onNodeWithTag("file_query").assertIsDisplayed()
        shot("search")
    }

    private fun click(tag: String) {
        ui.waitUntil(5000) { ui.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size == 1 }
        ui.onNodeWithTag(tag).performClick()
    }

    private fun shot(name: String, verifyBars: Boolean = false) {
        ui.waitForIdle()
        // SurfaceView 帧与窗口动画由系统合成，Compose 空闲时可能仍是上一页。
        android.os.SystemClock.sleep(650)
        val image = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        File(ui.activity.filesDir, "$name.png").outputStream().use {
            assertTrue(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
        try {
            if (verifyBars) {
                // 测试片以 640 × 360 在左上角播放。避开时间码，检查下半幅是否出现大片灰块。
                val samples = (1..39).sumOf { x ->
                    (1..12).count { y ->
                        val pixel = image.getPixel(x * 16, 140 + y * 16)
                        val r = Color.red(pixel)
                        val g = Color.green(pixel)
                        val b = Color.blue(pixel)
                        maxOf(r, g, b) - minOf(r, g, b) > 135
                    }
                }
                assertTrue("$name color bars: $samples/468", samples > 320)
            }
        } finally {
            image.recycle()
        }
    }
}
