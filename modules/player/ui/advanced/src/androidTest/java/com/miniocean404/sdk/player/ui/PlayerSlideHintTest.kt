package com.miniocean404.sdk.player.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.MainTestClock
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlayerSlideHintTest {
    private val motion =
        object : MotionDurationScale {
            override var scaleFactor = 1f
        }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(ComposeUiTestConfig(effectContext = motion))

    private val state = PlayerUiState()

    private fun showPlayer() {
        compose.setContent {
            Box(Modifier.size(320.dp, 144.dp).background(Color.Black).testTag("viewport")) { PlayerSlideHint(state) }
        }
    }

    private fun changeHint(update: PlayerUiState.() -> Unit) =
        compose.runOnIdle {
            state.update()
            // 手动推进测试时钟前，先提交这一帧应当接收的手势状态。
            Snapshot.sendApplyNotifications()
        }

    private fun inspectFrames(inspect: MainTestClock.() -> Unit) {
        compose.mainClock.autoAdvance = false
        try {
            compose.mainClock.inspect()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun wideAndThinMatchReferenceBoundsInsideThePlayer() {
        showPlayer()
        val viewport = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        val scale = viewport.height / 1080f
        for ((thin, height) in listOf(false to 105, true to 16)) {
            changeHint {
                updateSlideHint(fraction = 0.5f, brightness = true, thin = thin)
                updateSlideHintVisible(true)
            }
            val tag = if (thin) "playerBrightnessHintThin" else "playerBrightnessHintWide"
            val hint = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertEquals(530 * scale, hint.width, 1f)
            assertEquals(height * scale, hint.height, 1f)
            assertEquals(42 * scale, hint.top - viewport.top, 1f)
            assertEquals(viewport.center.x, hint.center.x, 1f)
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun newAdjustmentCanExpandFromAnExitingThinBar() {
        showPlayer()
        changeHint {
            updateSlideHint(fraction = 0.3f, brightness = true, thin = true)
            updateSlideHintVisible(true)
        }
        val thin = compose.onNodeWithTag("playerBrightnessHintThin")
        val thinHeight = thin.fetchSemanticsNode().boundsInRoot.height
        val expandedHeight =
            compose
                .onNodeWithTag("viewport")
                .fetchSemanticsNode()
                .boundsInRoot.height * 105 / 1080

        fun fillLightness(node: SemanticsNodeInteraction): Float {
            val pixels = node.captureToImage().toPixelMap()
            return pixels[pixels.width / 4, pixels.height / 2].red
        }
        inspectFrames {
            changeHint { updateSlideHintVisible(false) }
            advanceTimeBy(64)
            assertEquals(thinHeight, thin.fetchSemanticsNode().boundsInRoot.height, 1f)
            val exitingLightness = fillLightness(thin)
            assertTrue("Exit opacity $exitingLightness", exitingLightness in 0.1f..0.95f)

            changeHint {
                updateSlideHint(fraction = 0.7f, brightness = false, thin = false)
                updateSlideHintVisible(true)
            }
            val volume = compose.onNodeWithTag("playerVolumeHintWide")
            advanceTimeByFrame()
            assertEquals(exitingLightness, fillLightness(volume), 0.15f)
            advanceTimeBy(32)
            val reopeningHeight = volume.fetchSemanticsNode().boundsInRoot.height
            assertTrue("Reopening height $reopeningHeight", reopeningHeight in (thinHeight + 1f)..(expandedHeight - 1f))
            advanceTimeBy(600)
            assertEquals(expandedHeight, volume.fetchSemanticsNode().boundsInRoot.height, 1f)

            changeHint { updateSlideHintVisible(false) }
            advanceTimeBy(300)
            volume.assertDoesNotExist()
        }
    }

    @Test
    fun disabledMotionAppliesTheNewShapeAndHidesWithoutATween() {
        motion.scaleFactor = 0f
        showPlayer()
        changeHint {
            updateSlideHint(fraction = 0.25f, brightness = false, thin = false)
            updateSlideHintVisible(true)
        }
        val viewport = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        inspectFrames {
            changeHint {
                updateSlideHint(fraction = 0.75f, brightness = false, thin = true)
            }
            advanceTimeBy(32)
            val thin = compose.onNodeWithTag("playerVolumeHintThin")
            val node = thin.fetchSemanticsNode()
            assertEquals(viewport.height * 16 / 1080, node.boundsInRoot.height, 1f)
            assertEquals(0.75f, node.config[SemanticsProperties.ProgressBarRangeInfo].current, 0f)

            changeHint { updateSlideHintVisible(false) }
            advanceTimeBy(48)
            thin.assertDoesNotExist()
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun dragUpdatesTheWhiteFillWhileTheShellIsNarrowing() {
        showPlayer()
        changeHint {
            updateSlideHint(fraction = 0.25f, brightness = true, thin = false)
            updateSlideHintVisible(true)
        }
        val wide = compose.onNodeWithTag("playerBrightnessHintWide").captureToImage().toPixelMap()
        assertTrue(wide[wide.width / 2, wide.height / 2].red in 0.12f..0.20f)
        inspectFrames {
            changeHint {
                updateSlideHint(fraction = 0.75f, brightness = true, thin = true)
            }
            advanceTimeBy(64)
            val moving = compose.onNodeWithTag("playerBrightnessHintThin").captureToImage().toPixelMap()
            assertTrue(moving.height in 3 until wide.height)
            assertTrue(moving[moving.width / 2, moving.height / 2].red > 0.95f)
        }
    }
}
