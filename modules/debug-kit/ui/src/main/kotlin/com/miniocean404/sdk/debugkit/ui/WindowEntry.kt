package com.miniocean404.sdk.debugkit.ui

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object WindowEntry : Application.ActivityLifecycleCallbacks {
    private const val PREF = "windowEntry.v1"
    private const val KEYS = 1
    private const val FINGERS = 2
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val writes = Mutex()
    private val resumed = mutableMapOf<Activity, EntryCallback?>()
    private var mode: Int? by mutableStateOf(null)
    private var installed = false

    fun install(app: Application) {
        if (installed) return
        installed = true
        app.registerActivityLifecycleCallbacks(this)
        scope.launch {
            DebugUiPreferences.load(PREF, "0", { raw ->
                raw.toInt().also { require(it in 0..3) { "Invalid saved window entry mode" } }
            }, ::applyMode)
        }
    }

    private fun applyMode(value: Int) {
        mode = value
        resumed.keys.toList().forEach(::refresh)
    }

    private fun refresh(activity: Activity) {
        val value = mode ?: 0
        val window = activity.window
        val existing = resumed[activity]
        if (value == 0) {
            if (existing != null) {
                existing.keys = false
                existing.fingers = false
                if (window.callback === existing) window.callback = existing.host
            }
            resumed[activity] = null
        } else {
            val entry =
                existing ?: EntryCallback(
                    window.callback,
                    ViewConfiguration.get(activity).scaledTouchSlop,
                    DebugKitPanel::open,
                ).also { window.callback = it }
            entry.keys = value and KEYS != 0
            entry.fingers = value and FINGERS != 0
            resumed[activity] = entry
        }
    }

    override fun onActivityResumed(activity: Activity) = refresh(activity)

    override fun onActivityPaused(activity: Activity) {
        val entry = resumed.remove(activity) ?: return
        entry.keys = false
        entry.fingers = false
        if (activity.window.callback === entry) activity.window.callback = entry.host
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

    @Composable
    fun Settings() {
        Option(KEYS, "Ctrl + Shift + D 打开面板", "keys")
        Option(FINGERS, "三指同时按下打开面板", "fingers")
    }

    @Composable
    private fun Option(
        flag: Int,
        label: String,
        tag: String,
    ) {
        val enabled = ((mode ?: 0) and flag) != 0
        Row(
            Modifier
                .fillMaxWidth()
                .testTag("debugkit.window.$tag")
                .toggleable(enabled, enabled = mode != null, role = Role.Switch) { checked ->
                    val current = checkNotNull(mode)
                    val value = if (checked) current or flag else current and flag.inv()
                    applyMode(value)
                    scope.launch { writes.withLock { DebugUiPreferences.write(PREF, value.toString()) } }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f))
            Switch(enabled, onCheckedChange = null)
        }
    }
}
