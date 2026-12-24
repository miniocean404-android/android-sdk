package com.miniocean404.sdk.debugkit.ui

import android.app.Dialog
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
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
import kotlin.math.abs
import kotlin.math.roundToInt

class BadgeHostActivity : ComponentActivity() {
    var clicks = 0
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Button({ clicks++ }, Modifier.testTag("business.action")) { Text("业务操作") }
            }
        }
    }
}

class BadgeTest {
    @get:Rule val compose = createAndroidComposeRule<BadgeHostActivity>()

    private val previousContent = DebugKitPanel.content
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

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

    private fun bounds(tag: String): Rect {
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithTag(tag)
                .fetchSemanticsNodes()
                .singleOrNull()
                ?.boundsInWindow
                ?.isEmpty == false
        }
        return compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
    }

    private fun screenPoint(point: Offset): android.graphics.Point {
        val origin = IntArray(2)
        val window = IntArray(2)
        compose.activityRule.scenario.onActivity { activity ->
            activity.window.decorView.getLocationOnScreen(origin)
            activity.window.decorView.getLocationInWindow(window)
        }
        return android.graphics.Point(
            point.x.roundToInt() + origin[0] - window[0],
            point.y.roundToInt() + origin[1] - window[1],
        )
    }

    @Test
    fun separateModalDialogKeepsTouchAboveDecorBadge() {
        val point = screenPoint(bounds("debugkit.open").center)
        val hostActivity = compose.activity
        check(!SystemWindowMode.enabled) { "This scenario requires the DecorView badge" }
        lateinit var dialog: Dialog
        var clicks = 0
        compose.activityRule.scenario.onActivity { activity ->
            dialog = Dialog(activity)
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            dialog.setCancelable(false)
            dialog.setContentView(
                android.widget.Button(activity).apply {
                    id = android.R.id.button1
                    text = "业务操作"
                    setOnClickListener { clicks++ }
                },
            )
            requireNotNull(dialog.window).setBackgroundDrawable(ColorDrawable(Color.WHITE))
            dialog.show()
            requireNotNull(dialog.window).setLayout(MATCH_PARENT, MATCH_PARENT)
        }
        try {
            val button = requireNotNull(device.wait(Until.findObject(By.res("android", "button1")), 5_000))
            compose.waitUntil(5_000) {
                compose.runOnUiThread { dialog.window?.decorView?.hasWindowFocus() == true }
            }
            check(button.visibleBounds.contains(point.x, point.y)) { "Dialog did not cover badge at $point" }
            check(device.click(point.x, point.y))
            compose.waitUntil(5_000) { compose.runOnUiThread { clicks == 1 } }
            compose.runOnIdle {
                check(dialog.isShowing)
                check(!DebugKitPanel.isOpen) { "Decor badge consumed the dialog click" }
            }
        } finally {
            compose.runOnUiThread { dialog.dismiss() }
        }
        compose.waitUntil(5_000) { compose.runOnUiThread { hostActivity.hasWindowFocus() } }
        check(device.click(point.x, point.y))
        compose.waitUntil(5_000) { DebugKitPanel.isOpen }
    }

    @Test
    fun draggingBadgeToOppositeEdgeLeavesBusinessButtonTouchable() {
        val hostActivity = compose.activity
        val area = bounds("debugkit.badge.area")
        val badge = bounds("debugkit.open")
        val targetRight = badge.center.x < area.center.x
        val from = screenPoint(badge.center)
        val endX = area.left + area.width * if (targetRight) 0.8f else 0.2f
        val to = screenPoint(Offset(endX, badge.center.y))
        check(device.swipe(from.x, from.y, to.x, to.y, 25))
        awaitDocked(targetRight)
        val host = screenPoint(bounds("business.action").center)
        check(device.click(host.x, host.y))
        compose.waitUntil(5_000) { compose.runOnUiThread { hostActivity.clicks == 1 } }

        compose.activityRule.scenario.recreate()
        awaitDocked(targetRight)

        val previous = compose.activity.requestedOrientation
        val rotateToLandscape = compose.activity.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val requested = if (rotateToLandscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val expected = if (rotateToLandscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
        try {
            compose.activityRule.scenario.onActivity { it.requestedOrientation = requested }
            compose.waitUntil(5_000) {
                InstrumentationRegistry
                    .getInstrumentation()
                    .targetContext.resources.configuration.orientation == expected
            }
            awaitDocked(targetRight, landscape = rotateToLandscape)
        } finally {
            compose.activityRule.scenario.onActivity { it.requestedOrientation = previous }
        }
    }

    private fun awaitDocked(
        right: Boolean,
        landscape: Boolean? = null,
    ) {
        compose.waitUntil(5_000) {
            val area =
                compose
                    .onAllNodesWithTag("debugkit.badge.area")
                    .fetchSemanticsNodes(atLeastOneRootRequired = false)
                    .singleOrNull()
                    ?.boundsInWindow
            val badge =
                compose
                    .onAllNodesWithTag("debugkit.open")
                    .fetchSemanticsNodes(atLeastOneRootRequired = false)
                    .singleOrNull()
                    ?.boundsInWindow
            area != null && badge != null && !badge.isEmpty &&
                (landscape == null || landscape == (area.width > area.height)) &&
                abs(if (right) badge.right - area.right else badge.left - area.left) <= 1f
        }
        check(!DebugKitPanel.isOpen) { "Dragging the badge opened the panel" }
    }

    @Test
    fun temporarilyHidingBadgeKeepsEntryEnabledAndExternalOpenWorks() {
        bounds("debugkit.open")
        compose.onNodeWithTag("debugkit.open").performClick()
        compose.onNodeWithTag("debugkit.badge.hide").performClick()
        compose.onAllNodesWithTag("debugkit.open").assertCountEquals(0)
        compose.runOnIdle { DebugKitPanel.open() }
        compose.onNodeWithTag("debugkit.badge.enabled").assertIsOn()
        compose.onNodeWithTag("debugkit.badge.restore").performClick()
        compose.onNodeWithTag("debugkit.close").performClick()
        compose.activityRule.scenario.recreate()
        bounds("debugkit.open")
        compose.onAllNodesWithTag("debugkit.open").assertCountEquals(1)
    }
}
