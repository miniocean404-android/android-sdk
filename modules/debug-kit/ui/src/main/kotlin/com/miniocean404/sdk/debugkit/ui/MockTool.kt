package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.debugkit.core.mock.MockHeader
import com.miniocean404.sdk.debugkit.core.mock.MockMatch
import com.miniocean404.sdk.debugkit.core.mock.MockPattern
import com.miniocean404.sdk.debugkit.core.mock.MockRule
import com.miniocean404.sdk.debugkit.core.mock.MockRules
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
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val compact = classifyWindowSize(maxWidth, maxHeight).widthClass == WindowWidthClass.Compact
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(if (compact) 8.dp else 20.dp)) {
            error?.let { Text(it, Modifier.testTag("mock.error"), color = MaterialTheme.colorScheme.error) }
            val edit = draft
            if (edit == null) {
                LazyColumn(Modifier.fillMaxSize().testTag("mock.list"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        controls()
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
                        Column {
                            Text(rule.name, style = MaterialTheme.typography.titleMedium)
                            Text("${rule.serviceId?.let { "跨环境 · $it" } ?: rule.environmentId} · ${rule.method.value} ${rule.path.value}")
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                FilterChip(
                                    rule.enabled,
                                    { persist { rules.save(rule.copy(enabled = !rule.enabled)) } },
                                    { Text(if (rule.enabled) "已启用" else "已禁用") },
                                    Modifier.testTag("mock.toggle.${rule.id}"),
                                    enabled = !busy,
                                )
                                TextButton({
                                    error = null
                                    draft = rule
                                }, Modifier.testTag("mock.edit.${rule.id}"), enabled = !busy) { Text("编辑") }
                                TextButton(
                                    { deleting = rule.id },
                                    Modifier.testTag("mock.delete.${rule.id}"),
                                    enabled = !busy,
                                ) { Text("删除") }
                                order(rule)
                            }
                        }
                    }
                }
            } else {
                key(edit.id) {
                    MockEditor(edit, { draft = it }, advanced, busy, {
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
    busy: Boolean,
    cancel: () -> Unit,
    save: (() -> MockRule) -> Unit,
) {
    var status by rememberSaveable { mutableStateOf(draft.status.toString()) }
    var headers by rememberSaveable { mutableStateOf(draft.headers.joinToString("\n") { "${it.name}: ${it.value}" }) }
    Column(Modifier.verticalScroll(rememberScrollState()).testTag("mock.editor"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MockField("规则名称", draft.name, "name") { change(draft.copy(name = it)) }
        PatternField("方法", "method", draft.method) { change(draft.copy(method = it)) }
        advanced(draft, change)
        if (draft.serviceId == null) PatternField("主机", "host", draft.host) { change(draft.copy(host = it)) }
        PatternField(if (draft.serviceId == null) "路由后路径" else "逻辑路径", "path", draft.path) { change(draft.copy(path = it)) }
        MockField("响应状态码", status, "status") { status = it }
        MockField("响应头（每行 名称: 值）", headers, "headers", singleLine = false) { headers = it }
        MockField("响应正文", draft.body, "body", singleLine = false) { change(draft.copy(body = it)) }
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
