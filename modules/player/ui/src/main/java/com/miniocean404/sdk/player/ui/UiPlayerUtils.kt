package com.miniocean404.sdk.player.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Point
import android.os.Build
import android.util.TypedValue
import android.view.MotionEvent
import android.view.WindowManager

internal object UiPlayerUtils {
    fun stringForTime(timeMs: Int): String {
        var ms = timeMs
        if (ms < 0) ms = 0
        val totalSeconds = ms / 1000
        val seconds = totalSeconds % 60
        val minutes = (totalSeconds / 60) % 60
        val hours = totalSeconds / 3600
        return if (hours > 0) {
            "$hours:${two(minutes)}:${two(seconds)}"
        } else {
            "${two(minutes)}:${two(seconds)}"
        }
    }

    private fun two(value: Int): String = value.toString().padStart(2, '0')

    fun safeTimeMs(timeMs: Long): Int {
        if (timeMs <= 0) return 0
        if (timeMs > Int.MAX_VALUE) return Int.MAX_VALUE
        return timeMs.toInt()
    }

    fun scanForActivity(context: Context?): Activity? {
        if (context == null) return null
        if (context is Activity) return context
        if (context is ContextWrapper) return scanForActivity(context.baseContext)
        return null
    }

    fun getScreenWidth(
        context: Context,
        isIncludeNav: Boolean,
    ): Int = screenSize(context, isIncludeNav).x

    fun getScreenHeight(
        context: Context,
        isIncludeNav: Boolean,
    ): Int = screenSize(context, isIncludeNav).y

    fun isEdge(
        context: Context,
        e: MotionEvent,
    ): Boolean {
        val edgeSize = dp2px(context, 40f)
        val physical = physicalScreenSize(context)
        return e.rawX < edgeSize ||
            e.rawX > physical.x - edgeSize ||
            e.rawY < edgeSize ||
            e.rawY > physical.y - edgeSize
    }

    /**
     * @param isIncludeNav true 返回物理屏幕尺寸，false 返回当前窗口尺寸。
     */
    private fun screenSize(
        context: Context,
        isIncludeNav: Boolean,
    ): Point = if (isIncludeNav) physicalScreenSize(context) else windowSize(context)

    private fun windowSize(context: Context): Point {
        val windowManager = windowManager(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets =
                metrics.windowInsets.getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type
                        .systemBars(),
                )
            return Point(
                bounds.width() - insets.left - insets.right,
                bounds.height() - insets.top - insets.bottom,
            )
        }
        return legacyDisplaySize(windowManager)
    }

    private fun physicalScreenSize(context: Context): Point {
        val windowManager = windowManager(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            return Point(bounds.width(), bounds.height())
        }
        return legacyRealDisplaySize(windowManager)
    }

    @Suppress("DEPRECATION")
    private fun legacyDisplaySize(windowManager: WindowManager): Point {
        val size = Point()
        windowManager.defaultDisplay.getSize(size)
        return size
    }

    @Suppress("DEPRECATION")
    private fun legacyRealDisplaySize(windowManager: WindowManager): Point {
        val size = Point()
        windowManager.defaultDisplay.getRealSize(size)
        return size
    }

    private fun windowManager(context: Context): WindowManager =
        checkNotNull(context.getSystemService(WindowManager::class.java)) {
            "WindowManager unavailable for ${context.javaClass.name}"
        }

    fun getSqrt(activity: Activity): Double {
        val physical = physicalScreenSize(activity)
        val metrics = activity.resources.displayMetrics
        val x = Math.pow((physical.x / metrics.xdpi).toDouble(), 2.0)
        val y = Math.pow((physical.y / metrics.ydpi).toDouble(), 2.0)
        return Math.sqrt(x + y)
    }

    fun dp2px(
        context: Context,
        dpValue: Float,
    ): Int =
        TypedValue
            .applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dpValue,
                context.resources.displayMetrics,
            ).toInt()
}
