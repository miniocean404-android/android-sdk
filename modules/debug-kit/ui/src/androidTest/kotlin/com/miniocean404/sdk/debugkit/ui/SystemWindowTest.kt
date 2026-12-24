package com.miniocean404.sdk.debugkit.ui

import android.app.Dialog
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.miniocean404.sdk.debugkit.environment.DebugPanelFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SystemWindowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Suppress("DEPRECATION")
    @Test
    fun overlayTypeFollowsTheApiBoundary() {
        assertEquals(WindowManager.LayoutParams.TYPE_PHONE, systemWindowType(24))
        assertEquals(WindowManager.LayoutParams.TYPE_PHONE, systemWindowType(25))
        assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, systemWindowType(26))
    }

    @Test
    fun systemBadgeOpensAboveDialogAndHalfPanelLeavesItsButtonTouchable() {
        val activity = compose.activity
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val pkg = activity.packageName
        val previousMode = device.executeShellCommand("appops get $pkg SYSTEM_ALERT_WINDOW")
        // A UID override is separate from the package override changed below.
        val packageLine = previousMode.lineSequence().map(String::trim).firstOrNull { it.startsWith("SYSTEM_ALERT_WINDOW:") }
        val mode =
            packageLine?.let {
                requireNotNull(Regex("^SYSTEM_ALERT_WINDOW: (allow|deny|ignore|default|foreground)\\b").find(it)).groupValues[1]
            } ?: "default"
        compose.waitUntil(5000) { SystemWindowMode.ready && PanelWindowState.preference != null }
        val oldPreference = requireNotNull(PanelWindowState.preference)
        val oldContainer = DebugKitPanel.container
        val oldSystem = SystemWindowMode.enabled || SystemWindowMode.blocked
        val oldOpen = DebugKitPanel.isOpen
        var dialog: Dialog? = null
        var clicks = 0
        try {
            device.executeShellCommand("appops set $pkg SYSTEM_ALERT_WINDOW allow")
            compose.waitUntil(5000) { Settings.canDrawOverlays(activity) }
            compose.runOnIdle {
                DebugKitPanel.close()
                DebugKitPanel.container = { ResizablePanel({ false }) { SystemWindowSettings() } }
                PanelWindowState.save(PanelPreference(half = true))
                SystemWindowMode.request(activity)
                dialog =
                    Dialog(activity).apply {
                        setContentView(
                            FrameLayout(activity).apply {
                                addView(
                                    Button(activity).apply {
                                        contentDescription = "systemWindow.businessAction"
                                        setOnClickListener { clicks++ }
                                    },
                                    FrameLayout.LayoutParams(180, 100, Gravity.TOP or Gravity.CENTER_HORIZONTAL),
                                )
                            },
                        )
                        show()
                        requireNotNull(window).setLayout(MATCH_PARENT, MATCH_PARENT)
                    }
            }
            requireNotNull(device.wait(Until.findObject(By.res("debugkit.open")), 5000)).click()
            assertTrue(device.wait(Until.hasObject(By.res("debugkit.panel.handle")), 5000))
            requireNotNull(device.wait(Until.findObject(By.desc("systemWindow.businessAction")), 5000)).click()
            compose.runOnIdle {
                assertEquals(1, clicks)
                assertFalse(DebugPanelFocus.ownsFocus(activity))
                PanelWindowState.save(PanelPreference(half = false))
            }
            compose.waitUntil(5000) {
                var focused = false
                compose.activityRule.scenario.onActivity { focused = DebugPanelFocus.ownsFocus(it) && !it.hasWindowFocus() }
                focused
            }
            compose.runOnIdle { PanelWindowState.save(PanelPreference(half = true)) }
            compose.waitUntil(5000) {
                var returnedToDialog = false
                compose.activityRule.scenario.onActivity {
                    returnedToDialog = !DebugPanelFocus.ownsFocus(it) && dialog?.window?.decorView?.hasWindowFocus() == true
                }
                returnedToDialog
            }
            device.pressBack()
            compose.waitUntil(5000) { dialog?.isShowing == false }
            compose.runOnIdle {
                assertTrue(DebugKitPanel.isOpen)
                PanelWindowState.save(PanelPreference(half = false))
            }
            compose.waitUntil(5000) {
                var focused = false
                compose.activityRule.scenario.onActivity { focused = DebugPanelFocus.ownsFocus(it) }
                focused
            }
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            compose.activityRule.scenario.onActivity { assertFalse(DebugPanelFocus.ownsFocus(it)) }
        } finally {
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            compose.runOnIdle {
                dialog?.dismiss()
                SystemWindowMode.select(oldSystem)
                PanelWindowState.save(oldPreference)
                DebugKitPanel.container = oldContainer
                if (oldOpen) DebugKitPanel.open() else DebugKitPanel.close()
            }
            device.executeShellCommand("appops set $pkg SYSTEM_ALERT_WINDOW $mode")
        }
    }
}
