package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.EnvironmentMode
import com.miniocean404.sdk.debugkit.environment.ModePresets

@Composable
internal fun ModeSettings(
    session: DebugSession,
    modes: ModePresets,
    draft: DebugEnvironmentConfig,
    change: (DebugEnvironmentConfig) -> Unit,
) {
    val presets = session.presets
    val label =
        when (modes.actual(presets, draft)) {
            EnvironmentMode.TEST -> "测试"
            EnvironmentMode.PRODUCTION -> "正式"
            EnvironmentMode.CUSTOM -> "自定义"
        }
    val id = if (draft.enabled) draft.environmentId else presets.defaultEnvironmentId
    Text("模式 · $label · $id", Modifier.testTag("env.mode.status"), style = MaterialTheme.typography.titleMedium)
    var error by remember(draft, modes) { mutableStateOf<String?>(null) }

    fun choose(mode: EnvironmentMode) {
        val candidate =
            try {
                modes.select(presets, draft, mode)
            } catch (e: IllegalArgumentException) {
                error = e.message
                return
            }
        change(candidate)
    }

    val available = modes.testEnvironmentId in presets.environments.keys
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ choose(EnvironmentMode.TEST) }, Modifier.testTag("env.mode.test"), enabled = available) {
            Text("切换到测试模式")
        }
        OutlinedButton({ choose(EnvironmentMode.PRODUCTION) }, Modifier.testTag("env.mode.production")) {
            Text("切换到正式模式")
        }
    }
    if (!available) {
        Text("宿主尚未接入测试环境预设", Modifier.testTag("env.mode.unavailable"))
    }
    error?.let { Text(it, Modifier.testTag("env.mode.error"), color = MaterialTheme.colorScheme.error) }
}
