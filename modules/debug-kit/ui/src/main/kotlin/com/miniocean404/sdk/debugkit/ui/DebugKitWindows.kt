package com.miniocean404.sdk.debugkit.ui

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow
import com.miniocean404.sdk.components.mini.MiniTheme

internal object DebugKitWindows : Application.ActivityLifecycleCallbacks {
    private var installed = false
    private val windows = mutableMapOf<Activity, ComposeView>()

    fun install(app: Application) {
        if (installed) return
        app.registerActivityLifecycleCallbacks(this)
        installed = true
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    override fun onActivityResumed(activity: Activity) {
        if (activity in windows) return
        val decor = activity.window.decorView as FrameLayout
        val view = ComposeView(activity)
        val owner = if (decor.findViewTreeLifecycleOwner() == null || decor.findViewTreeSavedStateRegistryOwner() == null) {
            PanelOwner().also {
                view.setViewTreeLifecycleOwner(it)
                view.setViewTreeSavedStateRegistryOwner(it)
                view.setParentCompositionContext(view.createLifecycleAwareWindowRecomposer(lifecycle = it.lifecycle))
            }
        } else null
        var open by mutableStateOf(false)
        fun showPanel(visible: Boolean) {
            open = visible
            view.layoutParams = layoutParams(visible)
        }
        view.setContent {
            CompositionLocalProvider(LocalAdaptiveWindow provides currentAdaptiveWindow()) {
                MiniTheme {
                    if (open) {
                        if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler { showPanel(false) }
                        Surface(Modifier.fillMaxSize()) {
                            HingeSafePane(Modifier.fillMaxSize().safeDrawingPadding()) {
                                Button({ showPanel(false) }, Modifier.align(Alignment.Center).testTag("debugkit.close")) {
                                    Text("收起调试面板")
                                }
                            }
                        }
                    } else {
                        Button({ showPanel(true) }, Modifier.semantics { testTagsAsResourceId = true }.testTag("debugkit.open")) { Text("调试") }
                    }
                }
            }
        }
        decor.addView(view, layoutParams(false))
        windows[activity] = view
        if (owner != null) {
            view.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: android.view.View) = Unit
                override fun onViewDetachedFromWindow(v: android.view.View) {
                    owner.lifecycle.currentState = Lifecycle.State.DESTROYED
                    v.removeOnAttachStateChangeListener(this)
                }
            })
        }
    }

    private fun layoutParams(open: Boolean): FrameLayout.LayoutParams {
        val size = if (open) MATCH_PARENT else WRAP_CONTENT
        return FrameLayout.LayoutParams(size, size, Gravity.CENTER_VERTICAL or Gravity.END)
    }

    override fun onActivityPaused(activity: Activity) {
        val view = windows.remove(activity) ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        view.disposeComposition()
    }

    override fun onActivityDestroyed(activity: Activity) = onActivityPaused(activity)
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}

private class PanelOwner : SavedStateRegistryOwner {
    override val lifecycle = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)
    override val savedStateRegistry get() = controller.savedStateRegistry

    init {
        controller.performRestore(null)
        lifecycle.currentState = Lifecycle.State.RESUMED
    }
}
