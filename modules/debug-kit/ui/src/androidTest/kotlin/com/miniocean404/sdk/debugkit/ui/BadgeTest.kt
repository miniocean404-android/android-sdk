package com.miniocean404.sdk.debugkit.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class BadgeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun temporarilyHidingBadgeKeepsEntryEnabledAndExternalOpenWorks() {
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("debugkit.open").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("debugkit.open").performClick()
        compose.onNodeWithTag("debugkit.badge.hide").performClick()
        compose.onAllNodesWithTag("debugkit.open").assertCountEquals(0)
        compose.runOnIdle { DebugKitPanel.open() }
        compose.onNodeWithTag("debugkit.badge.enabled").assertIsOn()
        compose.onNodeWithTag("debugkit.badge.restore").performClick()
        compose.onNodeWithTag("debugkit.close").performClick()
        compose.activityRule.scenario.recreate()
        compose.onAllNodesWithTag("debugkit.open").assertCountEquals(1)
    }
}
