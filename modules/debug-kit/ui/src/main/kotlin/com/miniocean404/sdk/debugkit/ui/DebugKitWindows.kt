package com.miniocean404.sdk.debugkit.ui

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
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
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.debugkit.environment.DebugSessionOwner

internal object DebugKitWindows : Application.ActivityLifecycleCallbacks {
    private var installed = false
    private val resumed = linkedSetOf<Activity>()
    private var attached: ComposeView? = null
    private var fallbackOwner: PanelOwner? = null

    fun install(app: Application) {
        if (installed) return
        DebugUiPreferences.initialize(app)
        loadBadgePreferences()
        SystemWindowMode.load(app)
        app.registerActivityLifecycleCallbacks(this)
        installed = true
    }

    override fun onActivityResumed(activity: Activity) {
        if (activity is QuickEntryActivity || activity is NotificationPermissionActivity) return
        SystemWindowMode.resumed(activity)
        resumed.add(activity)
        attachCurrent()
    }

    override fun onActivityPaused(activity: Activity) {
        resumed.remove(activity)
        attachCurrent()
    }

    private fun attachCurrent() {
        val activity = resumed.lastOrNull()
        if (attached?.context === activity) return
        attached?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.disposeComposition()
        }
        attached = null
        fallbackOwner?.lifecycle?.currentState = Lifecycle.State.DESTROYED
        fallbackOwner = null
        if (activity == null) return
        val decor = activity.window.decorView as FrameLayout
        val view = ComposeView(activity)
        if (decor.findViewTreeLifecycleOwner() == null || decor.findViewTreeSavedStateRegistryOwner() == null) {
            val owner = PanelOwner()
            fallbackOwner = owner
            view.setViewTreeLifecycleOwner(owner)
            view.setViewTreeSavedStateRegistryOwner(owner)
            view.setParentCompositionContext(view.createLifecycleAwareWindowRecomposer(lifecycle = owner.lifecycle))
        }
        view.setContent {
            CompositionLocalProvider(LocalDebugActivity provides activity) { DebugKitWindowContent() }
        }
        decor.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        attached = view
    }

    override fun onActivityDestroyed(activity: Activity) = onActivityPaused(activity)

    override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?,
    ) = Unit

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(
        activity: Activity,
        outState: Bundle,
    ) = Unit
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun DebugKitWindowContent() {
    CompositionLocalProvider(LocalAdaptiveWindow provides currentAdaptiveWindow()) {
        MiniTheme {
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(onSurface = MiniTheme.colors.foreground)) {
                Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    val session = (LocalDebugActivity.current.application as? DebugSessionOwner)?.debugSession
                    val problem = session?.recovery?.collectAsState()?.value
                    when {
                        session != null && problem != null -> Recovery(session, problem)
                        DebugUiPreferences.problem != null -> PreferenceRecovery()
                        session != null && session.config.collectAsState().value == null -> Unit
                        !SystemWindowMode.ready -> Unit
                        SystemWindowMode.blocked -> SystemWindowRecovery()
                        SystemWindowMode.enabled && DebugKitPanel.isOpen -> SystemPanelWindow()
                        DebugKitPanel.isOpen -> DebugKitPanel.container(DebugKitPanel.content)
                        else -> FloatingBadge(system = SystemWindowMode.enabled)
                    }
                }
            }
        }
    }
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
