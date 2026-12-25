package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.debugkit.core.mock.MockHeader
import com.miniocean404.sdk.debugkit.core.mock.MockMatch
import com.miniocean404.sdk.debugkit.core.mock.MockPattern
import com.miniocean404.sdk.debugkit.core.mock.MockRule
import com.miniocean404.sdk.debugkit.core.mock.MockRules
import com.miniocean404.sdk.debugkit.okhttp.NetworkRedaction
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.UUID

@Composable
public fun MockTool(
    rules: MockRules,
    environmentId: String,
    controls: @Composable () -> Unit = {},
    advanced: @Composable (MockRule, (MockRule) -> Unit) -> Unit = { _, _ -> },
    order: @Composable (MockRule) -> Unit = {},
) {
    MockToolContent(rules, environmentId, controls, advanced, order) { _, _ -> }
}

@Composable
internal fun MockToolContent(
    rules: MockRules,
    environmentId: String,
    controls: @Composable () -> Unit,
    advanced: @Composable (MockRule, (MockRule) -> Unit) -> Unit,
    order: @Composable (MockRule) -> Unit,
    resultFields: @Composable (MockRule, (MockRule) -> Unit) -> Unit,
) {
    val saved by rules.rules.collectAsState()
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable(environmentId, stateSaver = draftSaver) { mutableStateOf<MockRule?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun persist(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: IllegalArgumentException) {
                error = failure.message ?: "请检查规则的匹配条件和响应"
            } catch (failure: IOException) {
                error = "读写 Mock 规则失败，请检查调试存储"
            } finally {
                busy = false
            }
        }
    }
    ToolBackHandler(deleting != null || draft != null) {
        if (deleting != null) {
            deleting = null
        } else if (!busy) {
            draft = null
            error = null
        }
    }
    HingeSafePane(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            error?.let { Text(NetworkRedaction.text(it), Modifier.testTag("mock.error"), color = MaterialTheme.colorScheme.error) }
            val edit = draft
            if (edit == null) {
                LazyColumn(
                    Modifier.fillMaxSize().testTag("mock.list"),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { controls() }
                    item {
                        Button({
                            error = null
                            draft =
                                MockRule(
                                    UUID.randomUUID().toString(),
                                    "",
                                    environmentId,
                                    MockPattern("GET"),
                                    MockPattern(""),
                                    MockPattern("/"),
                                )
                        }, Modifier.testTag("mock.add"), enabled = !busy) { Text("新建规则") }
                    }
                    items(saved, key = { it.id }) { rule ->
                        DebugSection {
                            val scopeLabel = rule.serviceId?.let { "跨环境 · $it" } ?: rule.environmentId
                            DebugSwitchRow(
                                NetworkRedaction.text(rule.name),
                                rule.enabled,
                                { checked -> persist { rules.save(rule.copy(enabled = checked)) } },
                                "mock.toggle.${NetworkRedaction.text(rule.id)}",
                                enabled = !busy,
                            )
                            DebugHint(NetworkRedaction.text("$scopeLabel · ${rule.method.value} ${rule.path.value}"))
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton({
                                    error = null
                                    draft = rule
                                }, Modifier.testTag("mock.edit.${NetworkRedaction.text(rule.id)}"), enabled = !busy) { Text("编辑") }
                                TextButton(
                                    { deleting = rule.id },
                                    Modifier.testTag("mock.delete.${NetworkRedaction.text(rule.id)}"),
                                    enabled = !busy,
                                ) { Text("删除") }
                                order(rule)
                            }
                        }
                    }
                }
            } else {
                key(edit.id) {
                    MockEditor(edit, { draft = it }, advanced, resultFields, busy, {
                        draft = null
                        error = null
                    }) { build ->
                        persist {
                            rules.save(build())
                            draft = null
                        }
                    }
                }
            }
        }
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除这条 Mock 规则？") },
            confirmButton = {
                TextButton({
                    deleting = null
                    persist { rules.remove(id) }
                }, Modifier.testTag("mock.delete.confirm")) { Text("删除") }
            },
            dismissButton = { TextButton({ deleting = null }, Modifier.testTag("mock.delete.cancel")) { Text("取消") } },
        )
    }
}

private val draftSaver =
    Saver<MockRule?, String>(
        save = { it?.let { rule -> Json.encodeToString(rule) } },
        restore = { Json.decodeFromString<MockRule>(it) },
    )

@Composable
private fun MockEditor(
    draft: MockRule,
    change: (MockRule) -> Unit,
    advanced: @Composable (MockRule, (MockRule) -> Unit) -> Unit,
    resultFields: @Composable (MockRule, (MockRule) -> Unit) -> Unit,
    busy: Boolean,
    cancel: () -> Unit,
    save: (() -> MockRule) -> Unit,
) {
    var status by rememberSaveable { mutableStateOf(draft.status.toString()) }
    var headers by rememberSaveable { mutableStateOf(draft.headers.joinToString("\n") { "${it.name}: ${it.value}" }) }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp)
            .testTag("mock.editor"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DebugSection("匹配规则") {
            MockField("规则名称", draft.name, "name") { change(draft.copy(name = it)) }
            PatternField("方法", "method", draft.method) { change(draft.copy(method = it)) }
            advanced(draft, change)
            if (draft.serviceId == null) PatternField("主机", "host", draft.host) { change(draft.copy(host = it)) }
            PatternField(if (draft.serviceId == null) "路由后路径" else "逻辑路径", "path", draft.path) { change(draft.copy(path = it)) }
        }
        DebugSection("模拟结果") {
            resultFields(draft, change)
            MockField("响应状态码", status, "status") { status = it }
            MockField("响应头（每行 名称: 值）", headers, "headers", singleLine = false) { headers = it }
            MockField("响应正文", draft.body, "body", singleLine = false) { change(draft.copy(body = it)) }
        }
        Row {
            Button({
                save {
                    val code = requireNotNull(status.toIntOrNull()) { "状态码必须是整数" }
                    val parsed =
                        headers
                            .lineSequence()
                            .filter { it.isNotBlank() }
                            .map { line ->
                                val separator = line.indexOf(':')
                                require(separator > 0) { "响应头格式应为 名称: 值" }
                                MockHeader(line.take(separator), line.substring(separator + 1).trim(' ', '\t'))
                            }.toList()
                    draft.copy(status = code, headers = parsed)
                }
            }, Modifier.testTag("mock.save"), enabled = !busy) { Text("保存") }
            TextButton(cancel, Modifier.testTag("mock.cancel"), enabled = !busy) { Text("取消") }
        }
    }
}

@Composable
private fun PatternField(
    label: String,
    id: String,
    pattern: MockPattern,
    change: (MockPattern) -> Unit,
) {
    MockField(label, pattern.value, id) { change(pattern.copy(value = it)) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (mode in MockMatch.entries) {
            val title =
                when (mode) {
                    MockMatch.EXACT -> "精确"
                    MockMatch.PREFIX -> "前缀"
                    MockMatch.REGEX -> "正则"
                }
            FilterChip(pattern.mode == mode, { change(pattern.copy(mode = mode)) }, { Text(title) }, Modifier.testTag("mock.$id.$mode"))
        }
    }
}

@Composable
private fun MockField(
    label: String,
    value: String,
    id: String,
    singleLine: Boolean = true,
    change: (String) -> Unit,
) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth().testTag("mock.$id"), label = { Text(label) }, singleLine = singleLine)
}
