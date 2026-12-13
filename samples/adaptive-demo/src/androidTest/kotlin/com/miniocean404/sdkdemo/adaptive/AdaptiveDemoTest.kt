package com.miniocean404.sdkdemo.adaptive

import android.app.UiAutomation
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AdaptiveDemoTest {
    @get:Rule val compose = createAndroidComposeRule<AdaptiveDemoActivity>()

    @Test
    fun releaseUpdatesWindowAndPaneSizeOnRotationAndRestoresSelection() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val pane = compose.onNodeWithTag("adaptive_demo_pane")
        val selection = compose.onNodeWithTag("adaptive_demo_selection")
        try {
            assertTrue(automation.setRotation(UiAutomation.ROTATION_FREEZE_0))
            compose.waitUntil(timeoutMillis = 10_000) { pane.fetchSemanticsNode().boundsInRoot.run { height > width } }
            selection.performClick().assertIsSelected()
            val portraitWindow = readout("adaptive_demo_window_size")
            val portraitPane = readout("adaptive_demo_pane_size")

            assertTrue(automation.setRotation(UiAutomation.ROTATION_FREEZE_90))
            compose.waitUntil(timeoutMillis = 10_000) {
                pane.fetchSemanticsNode().boundsInRoot.run { width > height } &&
                    readout("adaptive_demo_window_size") != portraitWindow &&
                    readout("adaptive_demo_pane_size") != portraitPane
            }
            compose.onNodeWithTag("adaptive_demo_hinge_count").assertIsDisplayed()
            selection.assertIsSelected()
        } finally {
            assertTrue(automation.setRotation(UiAutomation.ROTATION_UNFREEZE))
        }
    }

    private fun readout(id: String): String =
        compose
            .onNodeWithTag(id)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .single()
            .text
}
