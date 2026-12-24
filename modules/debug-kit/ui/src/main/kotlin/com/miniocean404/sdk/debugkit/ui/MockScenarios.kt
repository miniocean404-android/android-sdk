package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import com.miniocean404.sdk.debugkit.core.mock.MockFailure
import com.miniocean404.sdk.debugkit.core.mock.MockRule
import com.miniocean404.sdk.debugkit.core.mock.MockRules
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.EnvironmentMode
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
internal fun MockScenarios(
    session: DebugSession,
    rules: MockRules,
) {
    val config by session.config.collectAsState()
    val current = config ?: return
    val snapshot by produceState<EnvironmentSnapshot?>(null, session) { value = session.environmentStartup.await() }
    val active = snapshot ?: return
    val environment = active.environmentId
    val activity = LocalDebugActivity.current
    val saved by rules.rules.collectAsState()
    val message by session.message.collectAsState()
    val scope = rememberCoroutineScope()
    var moveError by remember { mutableStateOf<String?>(null) }
    val enabled = current.mockEnabled[environment] == true
    MockTool(
        rules,
        environment,
        controls = {
            Text("当前环境 · $environment")
            FilterChip(enabled, {
                val draft = current.copy(mockEnabled = current.mockEnabled + (environment to !enabled), mode = EnvironmentMode.CUSTOM)
                session.apply(activity, current, draft)
            }, { Text(if (enabled) "Mock 已开启" else "Mock 已关闭") }, Modifier.testTag("mock.master"))
            if (enabled && environment == session.presets.defaultEnvironmentId) {
                Text(
                    "正式环境已启用 Mock，命中规则的请求将返回模拟结果",
                    Modifier.testTag("mock.productionWarning"),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            FilterChip(current.disableMockOnColdStart, {
                session.apply(activity, current, current.copy(disableMockOnColdStart = !current.disableMockOnColdStart))
            }, { Text("冷启动时关闭 Mock") }, Modifier.testTag("mock.coldStart"))
            message?.let { Text(it, Modifier.testTag("mock.configMessage")) }
            moveError?.let { Text(it, Modifier.testTag("mock.orderError"), color = MaterialTheme.colorScheme.error) }
        },
        advanced = { rule, change -> ScenarioFields(rule, change, active.services.keys) },
        order = { rule ->
            for ((offset, label) in listOf(-1 to "上移", 1 to "下移")) {
                TextButton(
                    onClick = {
                        scope.launch {
                            moveError = null
                            try {
                                rules.move(rule.id, offset)
                            } catch (error: IllegalArgumentException) {
                                moveError = error.message
                            } catch (error: IOException) {
                                moveError = "排序保存失败，请检查调试存储"
                            }
                        }
                    },
                    modifier = Modifier.testTag("mock.move.${rule.id}.$offset"),
                    enabled = if (offset < 0) rule.id != saved.firstOrNull()?.id else rule.id != saved.lastOrNull()?.id,
                ) { Text(label) }
            }
        },
    )
}

@Composable
private fun ScenarioFields(
    rule: MockRule,
    change: (MockRule) -> Unit,
    services: Set<String>,
) {
    Text("规则作用域")
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        FilterChip(
            rule.serviceId == null,
            { change(rule.copy(serviceId = null)) },
            { Text("仅 ${rule.environmentId}") },
            Modifier.testTag("mock.scope.local"),
        )
        for (id in services) {
            FilterChip(
                rule.serviceId == id,
                { change(rule.copy(serviceId = id)) },
                { Text("跨环境 · $id") },
                Modifier.testTag("mock.scope.service.$id"),
            )
        }
    }
    var delay by rememberSaveable(rule.id) { mutableStateOf(rule.delayMillis.toString()) }
    OutlinedTextField(
        value = delay,
        onValueChange = {
            delay = it
            change(rule.copy(delayMillis = it.toLongOrNull() ?: -1))
        },
        modifier = Modifier.fillMaxWidth().testTag("mock.delay"),
        singleLine = true,
        isError = rule.delayMillis < 0,
        label = { Text("延迟（毫秒）") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        for (failure in MockFailure.entries) {
            val label =
                when (failure) {
                    MockFailure.NONE -> "返回响应"
                    MockFailure.TIMEOUT -> "模拟超时"
                    MockFailure.OFFLINE -> "模拟断网"
                }
            FilterChip(
                rule.failure == failure,
                { change(rule.copy(failure = failure)) },
                { Text(label) },
                Modifier.testTag("mock.failure.$failure"),
            )
        }
    }
}
