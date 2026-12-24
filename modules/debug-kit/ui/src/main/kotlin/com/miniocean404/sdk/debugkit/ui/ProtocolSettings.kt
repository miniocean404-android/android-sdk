package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.ProtocolChoice

@Composable
internal fun ProtocolSettings(
    session: DebugSession,
    draft: DebugEnvironmentConfig,
    change: (DebugEnvironmentConfig) -> Unit,
) {
    Text("协议设置", style = MaterialTheme.typography.titleMedium)
    ProtocolPicker("统一协议", "protocol.global", draft.protocol) { change(draft.copy(protocol = it)) }
    val retained =
        draft.serviceProtocols
            .filterValues { it != ProtocolChoice.FOLLOW }
            .keys
            .sorted()
    if (retained.isNotEmpty()) {
        Text("统一切换时保留独立协议：" + retained.joinToString("、"), Modifier.testTag("protocol.retained"))
    }
    val selected = draft.customEnvironments[draft.environmentId] ?: session.presets.environments.getValue(draft.environmentId)
    selected.services.keys.sorted().forEach { id ->
        ProtocolPicker(id, "protocol.service.$id", draft.serviceProtocols[id] ?: ProtocolChoice.FOLLOW) { choice ->
            val overrides =
                if (choice == ProtocolChoice.FOLLOW) draft.serviceProtocols - id else draft.serviceProtocols + (id to choice)
            change(draft.copy(serviceProtocols = overrides))
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ProtocolPicker(
    label: String,
    tag: String,
    current: ProtocolChoice,
    change: (ProtocolChoice) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ expanded = true }, Modifier.testTag(tag)) { Text(label + " · " + current.label()) }
        DropdownMenu(expanded, { expanded = false }, Modifier.semantics { testTagsAsResourceId = true }) {
            ProtocolChoice.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label()) },
                    onClick = {
                        expanded = false
                        change(choice)
                    },
                    modifier = Modifier.testTag(tag + "." + choice.name),
                )
            }
        }
    }
}

private fun ProtocolChoice.label(): String = if (this == ProtocolChoice.FOLLOW) "跟随" else name
