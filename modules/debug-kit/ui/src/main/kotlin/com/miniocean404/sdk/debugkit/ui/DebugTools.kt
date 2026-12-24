package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.EnvironmentMode
import com.miniocean404.sdk.debugkit.okhttp.NetworkRedaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal fun DebugKit.installTools() {
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
        session.config.combine(rules.rules) { config, _ -> config }.collect { config ->
            if (config == null) return@collect
            val id = session.environmentStartup.await().environmentId
            val mode = when (modes.actual(session.presets, config)) {
                EnvironmentMode.TEST -> "测试"
                EnvironmentMode.PRODUCTION -> "正式"
                EnvironmentMode.CUSTOM -> "自定义"
            }
            val count = rules.activeCount(id, config.mockEnabled[id] == true)
            DebugKitPanel.badgeText = NetworkRedaction.text("$mode · $id · Mock $count")
        }
    }
    ToolCatalog.register("network", "网络抓包", "诊断") { NetworkTool() }
    ToolCatalog.register("mock", "接口 Mock", "网络") { MockScenarios(session, rules) }
    ToolCatalog.register("environment", "环境管理", "配置") {
        EnvironmentTool(
            session,
            mode = { draft, change -> ModeSettings(session, modes, draft, change) },
            serial = { draft, change -> SerialSettings(serial, draft, change) },
            protocol = { draft, change ->
                if (session.presets.environments.getValue(session.presets.defaultEnvironmentId).services.isEmpty()) {
                    Text("宿主没有登记受管服务，无法切换协议或签名")
                } else {
                    ProtocolSettings(session, draft, change)
                }
            },
        )
    }
    ToolCatalog.register("cleanup", "环境数据清理", "配置") { CleanupTool(session) }
}

@Composable
internal fun Recovery(session: DebugSession, reason: String) {
    val activity = LocalDebugActivity.current
    val message by session.message.collectAsState()
    Surface(Modifier.fillMaxSize()) {
        HingeSafePane(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp).testTag("debugkit.recovery"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("启动恢复")
                Text(reason)
                message?.let { Text(NetworkRedaction.text(it)) }
                Text("重试会重新启动应用，不会再次执行清理。")
                Button({ session.recover(activity, false) }, Modifier.testTag("recovery.retry")) { Text("重试启动") }
                Button({ session.recover(activity, true) }, Modifier.testTag("recovery.previous")) { Text("恢复上个版本并重启") }
            }
        }
    }
}
