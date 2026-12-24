package com.miniocean404.sdk.debugkit.ui

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.Window
import kotlin.math.abs

internal class EntryCallback(
    val host: Window.Callback,
    private val slop: Int,
    private val open: () -> Unit,
) : Window.Callback by host {
    var keys = false
    var fingers = false
    private var keyDown: Long? = null
    private val starts = mutableMapOf<Int, Pair<Float, Float>>()
    private var candidate = false
    private var captured = false

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (keys && event.keyCode == KeyEvent.KEYCODE_D) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
                event.hasModifiers(KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON)
            ) {
                keyDown = event.downTime
                open()
                return true
            }
            if (keyDown == event.downTime) {
                if (event.action == KeyEvent.ACTION_UP) keyDown = null
                return true
            }
        }
        return host.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!fingers) return host.dispatchTouchEvent(event)
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            captured = false
            starts.clear()
            candidate = event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER
        }
        if (captured) {
            if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) captured = false
            return true
        }
        if (candidate) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                val i = event.actionIndex
                starts[event.getPointerId(i)] = event.getX(i) to event.getY(i)
                candidate = event.getToolType(i) == MotionEvent.TOOL_TYPE_FINGER
            }
            candidate = candidate && event.eventTime - event.downTime <= ViewConfiguration.getTapTimeout() &&
                action != MotionEvent.ACTION_POINTER_UP && action != MotionEvent.ACTION_UP &&
                action != MotionEvent.ACTION_CANCEL &&
                (0 until event.pointerCount).all { i ->
                    val start = starts[event.getPointerId(i)] ?: return@all false
                    abs(event.getX(i) - start.first) <= slop && abs(event.getY(i) - start.second) <= slop
                }
            if (candidate && action == MotionEvent.ACTION_POINTER_DOWN && event.pointerCount == 3) {
                captured = true
                val cancel = MotionEvent.obtain(event)
                try {
                    cancel.action = MotionEvent.ACTION_CANCEL
                    host.dispatchTouchEvent(cancel)
                } finally {
                    cancel.recycle()
                }
                open()
                return true
            }
        }
        return host.dispatchTouchEvent(event)
    }
}
