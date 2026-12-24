package com.miniocean404.sdk.debugkit.ui

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WindowEntryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun shortcutOpensOnceAndOrdinaryKeysReachHost() {
        compose.runOnIdle {
            val received = mutableListOf<Int>()
            val callback =
                object : Window.Callback by compose.activity.window.callback {
                    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                        received += event.keyCode
                        return true
                    }
                }
            var opens = 0
            val entry = EntryCallback(callback, 10) { opens++ }
            entry.keys = true

            fun key(
                action: Int,
                code: Int,
                repeat: Int = 0,
                meta: Int = 0,
            ) = KeyEvent(1L, 2L, action, code, repeat, meta)

            val modifiers = KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON
            assertTrue(entry.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_D, meta = modifiers)))
            assertTrue(entry.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_D, 1, modifiers)))
            assertTrue(entry.dispatchKeyEvent(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_D)))
            assertTrue(entry.dispatchKeyEvent(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)))
            assertEquals(1, opens)
            assertEquals(listOf(KeyEvent.KEYCODE_A), received)
        }
    }

    @Test
    fun threeFingerChordCancelsHostStreamOnceAndScrollPassesThrough() {
        compose.runOnIdle {
            val actions = mutableListOf<Int>()
            val host =
                object : Window.Callback by compose.activity.window.callback {
                    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                        actions += event.actionMasked
                        return true
                    }
                }
            var opens = 0
            val entry = EntryCallback(host, 10) { opens++ }
            entry.fingers = true

            fun touch(
                action: Int,
                count: Int,
                x: Float = 0f,
            ) {
                val event =
                    MotionEvent.obtain(
                        1,
                        2,
                        action,
                        count,
                        Array(count) { id ->
                            MotionEvent.PointerProperties().apply {
                                this.id = id
                                toolType = MotionEvent.TOOL_TYPE_FINGER
                            }
                        },
                        Array(count) { MotionEvent.PointerCoords().apply { this.x = x } },
                        0,
                        0,
                        1f,
                        1f,
                        0,
                        0,
                        InputDevice.SOURCE_TOUCHSCREEN,
                        0,
                    )
                try {
                    assertTrue(entry.dispatchTouchEvent(event))
                } finally {
                    event.recycle()
                }
            }

            val second = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            val third = MotionEvent.ACTION_POINTER_DOWN or (2 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            touch(MotionEvent.ACTION_DOWN, 1)
            touch(second, 2)
            touch(third, 3)
            touch(MotionEvent.ACTION_MOVE, 3)
            touch(MotionEvent.ACTION_UP, 1)
            assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL), actions)
            actions.clear()
            touch(MotionEvent.ACTION_DOWN, 1)
            touch(MotionEvent.ACTION_MOVE, 1, 40f)
            touch(second, 2, 40f)
            touch(third, 3, 40f)
            assertEquals(
                listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_DOWN),
                actions,
            )
            assertEquals(1, opens)
        }
    }
}
