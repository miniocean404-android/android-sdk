package com.miniocean404.sdk.debugkit.ui

import android.graphics.Rect
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ResizablePanelTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun halfHeightRemembersEachOrientationUntilDefaultChanges() {
        compose.waitUntil(5_000) { PanelWindowState.preference != null }
        compose.runOnIdle {
            val state = PanelWindowState
            val original = requireNotNull(state.preference)
            try {
                state.save(PanelPreference())
                assertEquals(500, state.halfHeight(1000, 160, false))
                state.drag(0.7f)
                state.finishDrag(landscape = false)
                state.drag(0.4f)
                state.finishDrag(landscape = true)
                assertEquals(700, state.halfHeight(1000, 160, false))
                assertEquals(160, state.halfHeight(200, 160, true))
                assertEquals(400, state.halfHeight(1000, 160, true))
                state.save(requireNotNull(state.preference).changeDefault(0.6f))
                assertEquals(600, state.halfHeight(1000, 160, false))
                assertEquals(600, state.halfHeight(1000, 160, true))
            } finally {
                state.clearDrag()
                state.save(original)
            }
        }
    }

    @Test
    fun coveredBusinessButtonReceivesTouchesOnlyOutsideHalfPanel() {
        val activity = compose.activity
        var clicks = 0
        lateinit var button: Button
        val original = DebugKitPanel.container
        compose.waitUntil(5_000) { PanelWindowState.preference != null }
        val previous = requireNotNull(PanelWindowState.preference)
        try {
            compose.runOnIdle {
                button = Button(activity)
                button.id = View.generateViewId()
                button.setOnClickListener { clicks++ }
                activity.setContentView(
                    FrameLayout(activity).apply {
                        val size = (48 * resources.displayMetrics.density).toInt()
                        addView(
                            button,
                            FrameLayout.LayoutParams(size * 2, size, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                                topMargin = size
                            },
                        )
                    },
                )
                PanelWindowState.save(PanelPreference())
                DebugKitPanel.container = { ResizablePanel({ false }) { PanelSettings() } }
                DebugKitPanel.open()
            }
            compose.onNodeWithTag("debugkit.panel.back").assertExists()
            tap(button)
            compose.runOnIdle { assertEquals(0, clicks) }
            compose.onNodeWithTag("debugkit.panel.defaultHalf").performClick()
            compose.onNodeWithTag("debugkit.panel.handle").assertExists()
            tap(button)
            compose.runOnIdle { assertEquals(1, clicks) }
        } finally {
            compose.runOnIdle {
                DebugKitPanel.close()
                DebugKitPanel.container = original
                PanelWindowState.save(previous)
            }
        }
    }

    private fun tap(view: View) {
        val rect = Rect()
        compose.runOnIdle { assertTrue(view.getGlobalVisibleRect(rect)) }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val time = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, rect.exactCenterX(), rect.exactCenterY(), 0)
            try {
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                instrumentation.sendPointerSync(event)
            } finally {
                event.recycle()
            }
        }
        instrumentation.waitForIdleSync()
    }

    @Test
    fun backFinishesEditingBeforeReturningFromDetailAndClosing() {
        var detail = true
        var navigations = 0
        val original = DebugKitPanel.container
        compose.waitUntil(5_000) { PanelWindowState.preference != null }
        try {
            compose.runOnIdle {
                DebugKitPanel.container = {
                    ResizablePanel(onNavigateBack = {
                        navigations++
                        detail.also { detail = false }
                    }) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            var value by remember { mutableStateOf("") }
                            TextField(value, { value = it }, Modifier.testTag("panel.test.input"))
                        }
                    }
                }
                DebugKitPanel.open()
            }
            compose.onNodeWithTag("panel.test.input").performClick().performTextInput("42")
            compose.waitUntil(5_000) { PanelWindowState.editing }
            compose.onNodeWithTag("debugkit.panel.back").performClick()
            compose.runOnIdle { assertEquals(0, navigations) }
            compose.onNodeWithTag("debugkit.panel.back").performClick()
            compose.onNodeWithTag("panel.test.input").assertExists()
            compose.runOnIdle { assertEquals(1, navigations) }
            compose.onNodeWithTag("debugkit.panel.back").performClick()
            compose.onNodeWithTag("panel.test.input").assertDoesNotExist()
        } finally {
            compose.runOnIdle {
                DebugKitPanel.close()
                DebugKitPanel.container = original
            }
        }
    }
}
