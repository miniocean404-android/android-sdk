package com.miniocean404.sdk.debugkit.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow
import com.miniocean404.sdk.debugkit.environment.DebugPanelFocus

@Composable
internal fun SystemBadgeWindow(
    modifier: Modifier,
    button: @Composable () -> Unit,
) {
    var origin by remember { mutableStateOf<IntOffset?>(null) }
    Spacer(modifier.onGloballyPositioned { origin = it.positionOnScreen().round() })
    origin?.let { SystemWindow(it, WRAP_CONTENT, WRAP_CONTENT, focusable = false, content = button) }
}

@Composable
internal fun SystemPanelWindow() {
    val host = LocalDebugActivity.current.window.decorView
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hostDensity = LocalDensity.current
    val hostWindow = currentAdaptiveWindow()
    var origin by remember { mutableStateOf<IntOffset?>(null) }
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionOnScreen().round() }) {
            val start = origin ?: return@BoxWithConstraints
            val available = constraints.maxHeight
            val minimum = with(hostDensity) { 160.dp.roundToPx() }
            val height = if (PanelWindowState.half) PanelWindowState.halfHeight(available, minimum, landscape) else available
            if (height <= 0 || constraints.maxWidth <= 0) return@BoxWithConstraints
            SystemWindow(
                start + IntOffset(0, available - height),
                constraints.maxWidth,
                height,
                focusable = !PanelWindowState.half || PanelWindowState.editing,
            ) {
                val overlay = LocalView.current
                val density = LocalDensity.current.density
                var offset by remember { mutableStateOf<IntOffset?>(null) }
                BoxWithConstraints(
                    Modifier.fillMaxSize().onGloballyPositioned {
                        offset =
                            if (host.isAttachedToWindow && host.display?.displayId == overlay.display?.displayId) {
                                val screen = IntArray(2)
                                host.getLocationOnScreen(screen)
                                IntOffset(screen[0], screen[1]) - it.positionOnScreen().round()
                            } else {
                                null
                            }
                    },
                ) {
                    val hinges =
                        offset
                            ?.let { delta ->
                                hostWindow.hinges.map { hinge ->
                                    val b = hinge.bounds

                                    fun x(v: Float) = ((v * hostDensity.density + delta.x) / density).dp

                                    fun y(v: Float) = ((v * hostDensity.density + delta.y) / density).dp
                                    hinge.copy(bounds = DpRect(x(b.left.value), y(b.top.value), x(b.right.value), y(b.bottom.value)))
                                }
                            }.orEmpty()
                    CompositionLocalProvider(
                        LocalPanelHostHeightPx provides available,
                        LocalAdaptiveWindow provides hostWindow.copy(size = classifyWindowSize(maxWidth, maxHeight), hinges = hinges),
                    ) { DebugKitPanel.container(DebugKitPanel.content) }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
internal fun systemWindowType(api: Int): Int = if (api >= 26) LayoutParams.TYPE_APPLICATION_OVERLAY else LayoutParams.TYPE_PHONE

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun SystemWindow(
    origin: IntOffset,
    width: Int,
    height: Int,
    focusable: Boolean,
    content: @Composable () -> Unit,
) {
    val activity = LocalDebugActivity.current
    val anchor = LocalView.current
    val composition = rememberCompositionContext()
    val currentContent by rememberUpdatedState(content)
    val type = systemWindowType(Build.VERSION.SDK_INT)
    val context =
        remember(activity) {
            if (Build.VERSION.SDK_INT >= 30) activity.createWindowContext(type, null) else activity
        }
    val wm = remember(context) { requireNotNull(context.getSystemService(WindowManager::class.java)) }
    val window =
        remember(context, anchor, composition) {
            OverlayRoot(context).apply {
                setViewTreeLifecycleOwner(anchor.findViewTreeLifecycleOwner())
                setViewTreeSavedStateRegistryOwner(anchor.findViewTreeSavedStateRegistryOwner())
                addView(
                    ComposeView(context).apply {
                        setParentCompositionContext(composition)
                        setContent {
                            CompositionLocalProvider(LocalDebugActivity provides activity) {
                                Box(Modifier.semantics { testTagsAsResourceId = true }) { currentContent() }
                            }
                        }
                    },
                )
            }
        }
    val params =
        remember(origin, width, height, focusable) {
            val flags =
                LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    (if (focusable) 0 else LayoutParams.FLAG_NOT_FOCUSABLE) or
                    (if (width == WRAP_CONTENT) LayoutParams.FLAG_LAYOUT_NO_LIMITS else 0)
            LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT).apply {
                // origin is measured from the physical top-left corner, even in RTL.
                gravity = Gravity.TOP or Gravity.LEFT
                x = origin.x
                y = origin.y
                softInputMode = LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
            }
        }
    DisposableEffect(window, wm) {
        var added = false
        if (Settings.canDrawOverlays(activity)) {
            try {
                wm.addView(window, params)
                added = true
            } catch (denied: WindowManager.BadTokenException) {
                SystemWindowMode.unavailable()
            } catch (denied: SecurityException) {
                SystemWindowMode.unavailable()
            }
        } else {
            SystemWindowMode.unavailable()
        }
        onDispose {
            if (added) wm.removeViewImmediate(window)
            (window.getChildAt(0) as ComposeView).disposeComposition()
        }
    }
    SideEffect {
        if (window.isAttachedToWindow && window.layoutParams !== params) {
            try {
                wm.updateViewLayout(window, params)
            } catch (denied: SecurityException) {
                SystemWindowMode.unavailable()
            }
        }
    }
    if (focusable) {
        DisposableEffect(activity, anchor, window) {
            val lifecycle = requireNotNull(anchor.findViewTreeLifecycleOwner()).lifecycle
            var registration: DebugPanelFocus? = null
            val observer =
                object : DefaultLifecycleObserver {
                    override fun onResume(owner: LifecycleOwner) {
                        registration = DebugPanelFocus.register(activity, anchor, window)
                    }

                    override fun onPause(owner: LifecycleOwner) {
                        registration?.close()
                        registration = null
                    }
                }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                registration?.close()
            }
        }
    }
    if (Build.VERSION.SDK_INT >= 33 && focusable) {
        DisposableEffect(window) {
            val dispatcher = window.findOnBackInvokedDispatcher()
            val callback = android.window.OnBackInvokedCallback { PanelWindowState.back() }
            dispatcher?.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            onDispose { dispatcher?.unregisterOnBackInvokedCallback(callback) }
        }
    }
}

private class OverlayRoot(
    context: Context,
) : FrameLayout(context) {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && PanelWindowState.onBack != null) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) PanelWindowState.back()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
