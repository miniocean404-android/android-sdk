package com.miniocean404.sdkdemo.debugkit

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class PanelTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensClosesAndReattachesOnceAfterRecreation() {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("debugkit.open").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("debugkit.open").performClick()
        compose.onNodeWithTag("debugkit.close").performClick()
        compose.activityRule.scenario.recreate()
        compose.onAllNodesWithTag("debugkit.open").assertCountEquals(1)
        compose.onNodeWithTag("debugkit.open").performClick()
        compose.onNodeWithTag("debugkit.close").performClick()
        compose.onAllNodesWithTag("debugkit.open").assertCountEquals(1)
    }
}
