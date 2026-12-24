package com.miniocean404.sdk.debugkit.ui

import android.app.Activity
import android.app.AppOpsManager
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

public val LocalDebugActivity: ProvidableCompositionLocal<Activity> =
    staticCompositionLocalOf {
        error("DebugKit needs a resumed host Activity")
    }

internal object SystemWindowMode {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val writes = Mutex()
    private var selected by mutableStateOf<Boolean?>(null)
    private var granted by mutableStateOf(false)
    private var requesting = false
    var problem by mutableStateOf<String?>(null)
        private set
    val ready get() = selected != null
    val enabled get() = selected == true && granted && problem == null
    val blocked get() = selected == true && !enabled

    fun load(app: Application) {
        val ops = requireNotNull(app.getSystemService(AppOpsManager::class.java))
        val main = Handler(Looper.getMainLooper())
        ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, app.packageName) { _, _ ->
            main.post {
                val allowed = Settings.canDrawOverlays(app)
                if (allowed && !granted) problem = null
                granted = allowed
            }
        }
        scope.launch { DebugUiPreferences.load("systemWindow", "false", String::toBooleanStrict) { selected = it } }
    }

    fun resumed(activity: Activity) {
        granted = Settings.canDrawOverlays(activity)
        if (requesting) {
            requesting = false
            if (granted) select(true) else problem = "未获得系统悬浮窗权限"
        } else if (granted) {
            problem = null
        }
    }

    fun select(system: Boolean) {
        selected = system
        problem = null
        scope.launch { writes.withLock { DebugUiPreferences.write("systemWindow", system.toString()) } }
    }

    fun request(activity: Activity) {
        granted = Settings.canDrawOverlays(activity)
        if (granted) {
            select(true)
            return
        }
        requesting = true
        try {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", activity.packageName, null)))
        } catch (failure: ActivityNotFoundException) {
            requesting = false
            problem = "未找到授权页面，请从系统设置中开启悬浮窗权限"
        }
    }

    fun unavailable() {
        problem = "系统拒绝显示悬浮窗，请检查授权或选择应用内模式"
    }
}

@Composable
public fun SystemWindowSettings() {
    val activity = LocalDebugActivity.current
    Column {
        Text(if (SystemWindowMode.enabled) "系统悬浮窗模式" else "应用内浮窗模式")
        SystemWindowMode.problem?.let { Text(it) }
        Text("系统悬浮窗可覆盖普通对话框，受保护窗口可能隐藏悬浮窗。")
        Button(
            onClick = { if (SystemWindowMode.enabled) SystemWindowMode.select(false) else SystemWindowMode.request(activity) },
            enabled = SystemWindowMode.ready,
            modifier = Modifier.testTag("debugkit.window.mode"),
        ) { Text(if (SystemWindowMode.enabled) "切换到应用内浮窗" else "启用系统悬浮窗") }
    }
}

@Composable
internal fun SystemWindowRecovery() {
    val activity = LocalDebugActivity.current
    Surface {
        Column {
            Text(SystemWindowMode.problem ?: "系统悬浮窗授权已撤销")
            Button({ SystemWindowMode.select(false) }, Modifier.testTag("debugkit.window.decor")) { Text("使用应用内浮窗") }
            Button({ SystemWindowMode.request(activity) }, Modifier.testTag("debugkit.window.authorize")) { Text("重新启用系统悬浮窗") }
        }
    }
}
