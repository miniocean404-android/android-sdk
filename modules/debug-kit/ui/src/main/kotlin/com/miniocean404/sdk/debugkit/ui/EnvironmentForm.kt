package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.EnvironmentDefinition
import com.miniocean404.sdk.debugkit.environment.EnvironmentPresets
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress

@Composable
internal fun EnvironmentForm(
    kind: String,
    item: String,
    config: DebugEnvironmentConfig,
    definition: EnvironmentDefinition,
    presets: EnvironmentPresets,
    redact: (String) -> String,
    onBack: () -> Unit,
    onSave: (DebugEnvironmentConfig) -> Unit,
) {
    fun maskSensitiveInput(value: String): VisualTransformation =
        if (redact(value) == value) VisualTransformation.None else PasswordVisualTransformation()

    val override = kind == "override"
    val adding = kind == "add"
    var id by rememberSaveable { mutableStateOf(if (adding) "" else config.environmentId) }
    var name by rememberSaveable { mutableStateOf(if (adding) "" else definition.displayName) }
    val initial =
        if (override) {
            mapOf(
                item to (config.serviceOverrides[item] ?: definition.services.getValue(item)),
            )
        } else {
            definition.services
        }
    val fields =
        initial.mapValues { (service, value) ->
            key(service) { rememberSaveable { mutableStateOf(value) } }
        }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    Text(
        if (override) {
            "覆盖服务地址"
        } else if (adding) {
            "新增自定义环境"
        } else {
            "编辑自定义环境"
        },
        style = MaterialTheme.typography.titleMedium,
    )
    if (adding) {
        OutlinedTextField(
            id,
            { id = it },
            Modifier.fillMaxWidth().testTag("env.id"),
            label = { Text("稳定环境 ID") },
            visualTransformation = maskSensitiveInput(id),
            singleLine = true,
        )
    }
    if (!override) {
        OutlinedTextField(
            name,
            { name = it },
            Modifier.fillMaxWidth().testTag("env.name"),
            label = { Text("显示名称") },
            visualTransformation = maskSensitiveInput(name),
            singleLine = true,
        )
    }
    fields.forEach { (service, input) ->
        OutlinedTextField(
            input.value,
            { input.value = it },
            Modifier.fillMaxWidth().testTag("env.address." + redact(service)),
            label = { Text(redact(service) + " 地址") },
            visualTransformation = maskSensitiveInput(input.value),
            singleLine = true,
        )
    }
    error?.let { Text(redact(it), Modifier.testTag("env.formError"), color = MaterialTheme.colorScheme.error) }

    fun saveDraft() {
        val stableId = id.trim()
        val addresses = fields.mapValues { it.value.value.trim() }
        val invalid =
            addresses.entries.firstOrNull { entry ->
                try {
                    ServiceAddress.parse(entry.value)
                    false
                } catch (_: IllegalArgumentException) {
                    true
                }
            }
        error =
            when {
                adding && stableId.isEmpty() -> "请输入环境 ID"
                adding && (stableId in presets.environments || stableId in config.customEnvironments) -> "该环境 ID 已存在"
                !override && name.isBlank() -> "请输入显示名称"
                invalid != null -> invalid.key + " 地址无效，请输入有效的 HTTP 或 HTTPS 服务地址"
                else -> null
            }
        if (error == null) {
            onSave(
                if (override) {
                    config.copy(serviceOverrides = config.serviceOverrides + addresses)
                } else {
                    config.copy(
                        customEnvironments = config.customEnvironments + (stableId to EnvironmentDefinition(name.trim(), addresses)),
                    )
                },
            )
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(::saveDraft, Modifier.testTag("env.saveForm")) { Text("加入草稿") }
        TextButton(onBack, Modifier.testTag("env.cancelForm")) { Text("取消编辑") }
    }
}
