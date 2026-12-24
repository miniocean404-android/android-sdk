package com.miniocean404.sdk.debugkit.environment

import android.app.Activity
import android.os.Build
import android.os.Looper
import android.view.View
import android.view.WindowManager
import java.lang.ref.WeakReference

/** Main-thread registration, scoped to a resumed DebugKit panel and its current DecorView anchor. */
public class DebugPanelFocus private constructor(
    private val host: Activity,
    private val anchor: View,
    private val panel: View,
) : AutoCloseable {
    override fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (current?.get() === this) current = null
    }

    @Suppress("DEPRECATION")
    private fun focusedFor(activity: Activity): Boolean {
        if (host !== activity || activity.isFinishing || activity.isDestroyed) return false
        val decor = activity.window.decorView
        val params = panel.layoutParams as? WindowManager.LayoutParams ?: return false
        val overlayType =
            if (Build.VERSION.SDK_INT >= 26) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            }
        return params.type == overlayType && panel.rootView === panel && anchor.rootView === decor &&
            anchor.isAttachedToWindow && anchor.isShown && decor.windowVisibility == View.VISIBLE &&
            panel.isAttachedToWindow && panel.isShown && panel.windowVisibility == View.VISIBLE &&
            panel.display?.displayId == decor.display?.displayId && panel.hasWindowFocus() &&
            (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
    }

    public companion object {
        private var current: WeakReference<DebugPanelFocus>? = null

        public fun register(
            host: Activity,
            anchor: View,
            panel: View,
        ): DebugPanelFocus {
            check(Looper.myLooper() == Looper.getMainLooper())
            return DebugPanelFocus(host, anchor, panel).also { current = WeakReference(it) }
        }

        public fun ownsFocus(activity: Activity): Boolean {
            check(Looper.myLooper() == Looper.getMainLooper())
            return current?.get()?.focusedFor(activity) == true
        }
    }
}
