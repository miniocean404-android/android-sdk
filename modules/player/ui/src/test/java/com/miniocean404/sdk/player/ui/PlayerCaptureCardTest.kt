package com.miniocean404.sdk.player.ui

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.runtime.key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import com.miniocean404.sdk.player.ui.state.VideoRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerCaptureCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun replacementGetsFiveSecondsFromLandingAndKeepsItsAspectRatio() {
        val ui = PlayerUiState()
        val pixels = Bitmap.createBitmap(128, 96, Bitmap.Config.ARGB_8888)

        fun frame(time: Long) = PlayerCapturedFrame(pixels, null, "影片", time)
        compose.mainClock.autoAdvance = false
        ui.showCapture(frame(0))
        compose.setContent {
            ui.captureCard?.let { capture ->
                key(capture) {
                    PlayerCaptureCard(capture, VideoRect(0, 0, 240, 180), false, ui::dismissCapture, {})
                }
            }
        }
        val card = compose.onNodeWithTag("playerCaptureCardShare")
        compose.mainClock.advanceTimeBy(600)
        card.assertIsDisplayed()
        val shell = compose.onNodeWithTag("playerCaptureCard").fetchSemanticsNode().boundsInRoot
        val photo = card.fetchSemanticsNode().boundsInRoot
        val clip = compose.onNodeWithTag("playerCaptureVideo").fetchSemanticsNode().boundsInRoot
        val close = compose.onNodeWithTag("playerCaptureCardClose").fetchSemanticsNode().boundsInRoot
        val disc = compose.onNodeWithTag("playerCaptureCountdown", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val dp = compose.density.density
        assertEquals(8 * dp, photo.left - shell.left, 1f)
        assertEquals(8 * dp, shell.right - clip.right, 1f)
        assertEquals(24 * dp, disc.width, 1f)
        org.junit.Assert.assertTrue(close.width >= 48 * dp && close.height >= 48 * dp)
        val firstId = card.fetchSemanticsNode().id
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(3, TimeUnit.SECONDS)
        val replacement = frame(1_000)
        compose.runOnUiThread { ui.showCapture(replacement) }
        compose.mainClock.advanceTimeBy(240)
        val size = compose.onNodeWithTag("playerCaptureThumbnail", useUnmergedTree = true).fetchSemanticsNode().size
        assertEquals(4f / 3, size.width.toFloat() / size.height, .04f)
        compose.mainClock.advanceTimeUntil(1_000) {
            compose
                .onAllNodesWithTag("playerCaptureCardShare")
                .fetchSemanticsNodes()
                .singleOrNull()
                ?.let { it.id != firstId } == true
        }
        looper.idleFor(4_800, TimeUnit.MILLISECONDS)
        assertSame(replacement, compose.runOnUiThread { ui.captureCard })
        card.assertIsDisplayed()
        looper.idleFor(250, TimeUnit.MILLISECONDS)
        compose.mainClock.advanceTimeByFrame()
        card.assertDoesNotExist()
    }
}
