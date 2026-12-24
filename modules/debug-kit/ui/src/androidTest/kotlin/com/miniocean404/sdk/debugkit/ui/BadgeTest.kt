package com.miniocean404.sdk.debugkit.ui

import android.app.AlertDialog
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class BadgeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val previousContent = DebugKitPanel.content

    @Before
    fun openSettingsDirectly() {
        compose.runOnIdle { DebugKitPanel.content = { DebugBadgeSettings() } }
    }

    @After
    fun restoreContent() {
        compose.runOnIdle {
            DebugKitPanel.close()
            DebugKitPanel.content = previousContent
        }
    }

    @Test
    fun separateModalDialogKeepsTouchAboveDecorBadge() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val point = requireNotNull(device.wait(Until.findObject(By.res("debugkit.open")), 5_000)).visibleCenter
        lateinit var dialog: AlertDialog
        compose.activityRule.scenario.onActivity { activity ->
            dialog =
                AlertDialog
                    .Builder(activity)
                    .setMessage("业务弹窗")
                    .setCancelable(false)
                    .show()
        }
        device.waitForIdle()
        device.click(point.x, point.y)
        device.waitForIdle()
        compose.activityRule.scenario.onActivity {
            check(dialog.isShowing && !DebugKitPanel.isOpen)
            dialog.dismiss()
        }
        compose.onNodeWithTag("debugkit.open").assertExists()
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun draggingBadgeToOppositeEdgeLeavesBusinessButtonTouchable() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        var clicks = 0
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, contentAlignment = Alignment.Center) {
                    Button({ clicks++ }, Modifier.testTag("business.action")) { Text("业务操作") }
                }
            }
        }
        val badge = requireNotNull(device.wait(Until.findObject(By.res("debugkit.open")), 5_000))
        val hostButton = requireNotNull(device.wait(Until.findObject(By.res("business.action")), 5_000))
        val centerX = hostButton.visibleCenter.x
        val from = badge.visibleCenter
        val startedRight = from.x > centerX
        val target = if (startedRight) centerX / 2 else centerX + centerX / 2
        device.swipe(from.x, from.y, target, from.y, 25)
        device.waitForIdle()
        check((badge.visibleCenter.x > centerX) != startedRight)
        hostButton.click()
        compose.runOnIdle { check(clicks == 1) }
        compose.activityRule.scenario.recreate()
        val restored = requireNotNull(device.wait(Until.findObject(By.res("debugkit.open")), 5_000))
        check((restored.visibleCenter.x > centerX) != startedRight)
    }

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
