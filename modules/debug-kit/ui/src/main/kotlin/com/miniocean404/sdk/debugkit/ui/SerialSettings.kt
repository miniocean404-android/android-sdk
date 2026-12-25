package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.SerialPolicy
import com.miniocean404.sdk.debugkit.environment.SerialSelection
import com.miniocean404.sdk.debugkit.environment.SerialSource

@Composable
internal fun SerialSettings(
    policy: SerialPolicy?,
    draft: DebugEnvironmentConfig,
    change: (DebugEnvironmentConfig) -> Unit,
) {
    DebugSection("业务设备 SN") {
        if (policy == null) {
            DebugHint("宿主尚未接入业务 SN 来源和校验策略", Modifier.testTag("env.serial.unavailable"))
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SerialOptions(policy, draft, change) }
        }
    }
}

@Composable
private fun SerialOptions(
    policy: SerialPolicy,
    draft: DebugEnvironmentConfig,
    change: (DebugEnvironmentConfig) -> Unit,
) {
    val selected = draft.serial
    FilterChip(
        selected.source == SerialSource.HOST,
        { change(draft.copy(serial = SerialSelection())) },
        { Text("跟随宿主") },
        modifier = Modifier.testTag("env.serial.host"),
    )
    if (!policy.supportsOverrides) {
        Text("宿主尚未授权任何服务使用覆盖的业务 SN", Modifier.testTag("env.serial.unavailable"))
        return
    }
    val ids = remember(policy) { policy.presetIds }
    ids.forEach { id ->
        val selection = SerialSelection(SerialSource.PRESET, id)
        FilterChip(
            selected == selection,
            { change(draft.copy(serial = selection)) },
            { Text(id) },
            modifier = Modifier.testTag("env.serial.preset." + id),
        )
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    FilterChip(
        selected.source == SerialSource.CUSTOM,
        { editing = true },
        { Text("自定义 SN") },
        modifier = Modifier.testTag("env.serial.custom"),
    )
    if (editing) {
        var input by rememberSaveable {
            mutableStateOf(if (selected.source == SerialSource.CUSTOM) selected.value.orEmpty() else "")
        }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("自定义业务 SN") },
            text = {
                OutlinedTextField(
                    input,
                    { input = it },
                    modifier = Modifier.fillMaxWidth().testTag("env.serial.input"),
                    label = { Text("业务 SN") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    {
                        change(draft.copy(serial = SerialSelection(SerialSource.CUSTOM, input)))
                        editing = false
                    },
                    Modifier.testTag("env.serial.use"),
                    enabled = input.isNotBlank(),
                ) { Text("使用此 SN") }
            },
            dismissButton = {
                TextButton({ editing = false }, Modifier.testTag("env.serial.cancel")) { Text("取消") }
            },
        )
    }
}
