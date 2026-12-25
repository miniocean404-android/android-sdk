package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.debugkit.core.mock.MockRules
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.EnvironmentMode
import com.miniocean404.sdk.debugkit.okhttp.NetworkRedaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.IOException

internal fun DebugKit.installTools() {
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
        var first = true
        session.config.combine(rules.rules) { config, _ -> config }.collect { config ->
            if (config == null) return@collect
            val id = session.environmentStartup.await().environmentId
            if (first && session.showCleanupReport) ToolCatalog.openCleanupReport()
            first = false
            val mode =
                when (modes.actual(session.presets, config)) {
                    EnvironmentMode.TEST -> "测试"
                    EnvironmentMode.PRODUCTION -> "正式"
                    EnvironmentMode.CUSTOM -> "自定义"
                }
            val count = rules.activeCount(id, config.mockEnabled[id] == true)
            DebugKitPanel.badgeText = NetworkRedaction.text("$mode · $id · Mock $count")
        }
    }
    ToolCatalog.register("mock", "接口 Mock", "网络", "模拟接口响应、延迟和错误", R.drawable.debug_tool_mock, 0xFF008374, 0xFF55D9BE) {
        MockScenarios(session, rules)
    }
    ToolCatalog.register("environment", "环境管理", "配置", "切换模式、服务地址和设备 SN", R.drawable.debug_tool_environment, 0xFFA76608, 0xFFFFC955) {
        EnvironmentTool(
            session,
            mode = { draft, change -> ModeSettings(session, modes, draft, change) },
            serial = { draft, change -> SerialSettings(serial, draft, change) },
            protocol = { draft, change ->
                if (session.presets.environments
                        .getValue(session.presets.defaultEnvironmentId)
                        .services
                        .isEmpty()
                ) {
                    DebugHint("宿主未接入受管服务，暂不能切换协议或签名。")
                } else {
                    ProtocolSettings(session, draft, change)
                }
            },
        )
    }
    ToolCatalog.register("cleanup", "环境数据清理", "配置", "按环境清理已登记的数据", R.drawable.debug_tool_cleanup, 0xFFCA4E69, 0xFFFF889A) {
        CleanupTool(session)
    }
}

@Composable
internal fun Recovery(
    session: DebugSession,
    reason: String,
) {
    val activity = LocalDebugActivity.current
    val kit = (activity.application as? DebugKitOwner)?.debugKit
    val history = kit?.history
    val scope = rememberCoroutineScope()
    val message by session.message.collectAsState()
    Surface(Modifier.fillMaxSize()) {
        HingeSafePane(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp).testTag("debugkit.recovery"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("启动恢复", style = MaterialTheme.typography.headlineSmall)
                DebugHint(reason)
                if (kit != null) {
                    RecoverMockRules(kit.rules) { session.recover(activity, false) }
                }
                if (history != null && history.legacyImportFailed) {
                    history.diagnostic
                        .collectAsState()
                        .value
                        ?.let { Text(it) }
                    if (!history.hasIsolatedHistory.collectAsState().value) {
                        Text("旧抓包记录未能导入。可保留原件并在启动后通过抓包工具重试。")
                        Button({
                            scope.launch {
                                try {
                                    history.isolateLegacyHistory()
                                    session.recover(activity, false)
                                } catch (_: IOException) {
                                    // The store's diagnostic above describes the failed operation.
                                }
                            }
                        }, Modifier.testTag("recovery.keepLegacy")) { Text("隔离旧记录并重启") }
                    }
                }
                DebugSection {
                    message?.let { Text(NetworkRedaction.text(it)) }
                    DebugHint("重启不会再次执行清理。")
                    Button({ session.recover(activity, false) }, Modifier.testTag("recovery.retry")) { Text("重试启动") }
                    if (!session.initialSavePending) {
                        OutlinedButton({ session.recover(activity, true) }, Modifier.testTag("recovery.previous")) { Text("恢复上个版本并重启") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecoverMockRules(
    rules: MockRules,
    restart: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val corruption by rules.corruption.collectAsState()
    val confirmed = corruption ?: return
    var saving by remember(confirmed) { mutableStateOf(false) }
    var error by remember(confirmed) { mutableStateOf<String?>(null) }
    DebugSection("Mock 规则损坏") {
        DebugHint("重试或恢复旧环境仍会读取同一份规则。隔离会保留原件，重启后所有环境使用空规则。")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button({
            saving = true
            scope.launch {
                val result = DebugUiPreferences.access { rules.isolateCorruptRules(confirmed) }
                saving = false
                result.onSuccess { restart() }.onFailure {
                    error = "隔离失败（${it.javaClass.simpleName}）。请检查存储或重试启动，重新核对规则。"
                }
            }
        }, Modifier.testTag("recovery.isolateMock"), enabled = !saving) { Text("保留原件并隔离重启") }
    }
}
