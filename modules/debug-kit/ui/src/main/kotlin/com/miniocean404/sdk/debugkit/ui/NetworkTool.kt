package com.miniocean404.sdk.debugkit.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.debugkit.core.network.MAX_BODY_LIMIT_BYTES
import com.miniocean404.sdk.debugkit.core.network.MIN_BODY_LIMIT_BYTES
import com.miniocean404.sdk.debugkit.core.network.NetworkRecord
import com.miniocean404.sdk.debugkit.okhttp.DebugNetwork
import com.miniocean404.sdk.debugkit.okhttp.PersistentNetworkStore
import com.miniocean404.sdk.debugkit.okhttp.buildRedactedCurl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private enum class NetworkAction { StopCapture, ClearHistory }

@Composable
internal fun NetworkTool() {
    val store = DebugNetwork.store
    val persistent = store as? PersistentNetworkStore
    val records by store.records.collectAsState()
    val enabled by store.enabled.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var failedOnly by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<NetworkAction?>(null) }
    val filtered =
        remember(records, query, failedOnly) {
            val term = query.trim()
            records.filter { row ->
                if (failedOnly && !row.failed) return@filter false
                term.isEmpty() ||
                    listOfNotNull(
                        row.url,
                        row.method,
                        row.environmentId,
                        row.partitionKey,
                        row.mockRuleName,
                        row.statusCode?.toString(),
                        row.failureStage?.name,
                        row.logicalRequestId,
                    ).any { it.contains(term, true) }
            }
        }
    val record = filtered.firstOrNull { it.selectionKey == selected }
    ToolBackHandler(confirmation != null || record != null || settings) {
        when {
            confirmation != null -> confirmation = null
            record != null -> selected = null
            else -> settings = false
        }
    }
    val action = confirmation
    if (action != null) {
        val stop = action == NetworkAction.StopCapture
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            item {
                DebugSection(if (stop) "关闭抓包并删除历史？" else "清空抓包历史？") {
                    Text(
                        if (stop) {
                            "关闭后将停止记录新请求，并永久删除所有分区的抓包历史。"
                        } else {
                            "将永久删除所有分区的抓包历史，包括当前筛选条件之外的记录。抓包开关保持当前状态。"
                        },
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ confirmation = null }, Modifier.testTag("network.cancel")) { Text("取消") }
                        Button(
                            onClick = {
                                if (stop) store.setPersistenceEnabled(false) else store.clear()
                                confirmation = null
                            },
                            modifier = Modifier.testTag("network.confirm"),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        ) { Text(if (stop) "关闭并删除历史" else "清空所有记录") }
                    }
                }
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = classifyWindowSize(maxWidth, maxHeight).widthClass != WindowWidthClass.Compact
        Row(Modifier.fillMaxSize()) {
            if (wide || record == null) {
                LazyColumn(
                    Modifier.weight(1f).testTag("network.list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        DebugSection {
                            DebugSwitchRow(
                                label = if (enabled) "正在抓包" else "抓包已关闭",
                                checked = enabled,
                                onCheckedChange = { capture ->
                                    if (capture) store.setPersistenceEnabled(true) else confirmation = NetworkAction.StopCapture
                                },
                                tag = "network.enabled",
                            )
                            OutlinedTextField(
                                query,
                                { query = it },
                                Modifier.fillMaxWidth().testTag("network.search"),
                                label = { Text("搜索请求、状态或来源") },
                                singleLine = true,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    failedOnly,
                                    { failedOnly = !failedOnly },
                                    { Text("仅失败") },
                                    Modifier.testTag("network.failedOnly"),
                                )
                                TextButton(
                                    { confirmation = NetworkAction.ClearHistory },
                                    Modifier.testTag("network.clear"),
                                    enabled = records.isNotEmpty(),
                                ) { Text("清空") }
                                if (persistent != null) {
                                    TextButton({
                                        selected = null
                                        settings = !settings
                                    }, Modifier.testTag("network.settings")) { Text(if (settings) "收起限额" else "抓包限额") }
                                }
                            }
                            if (persistent != null) {
                                val problem by persistent.diagnostic.collectAsState()
                                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                if (persistent.hasIsolatedHistory.collectAsState().value) {
                                    DebugHint("旧记录未导入，原件已保存在不参与备份的私有目录中。")
                                    TextButton(persistent::retryLegacyImport, Modifier.testTag("network.retryImport")) { Text("重新导入") }
                                }
                                if (settings) NetworkLimits(persistent)
                            }
                        }
                    }
                    if (filtered.isEmpty()) item { DebugSection { DebugHint(if (records.isEmpty()) "暂无网络记录" else "没有匹配的记录") } }
                    for ((unknown, rows) in filtered.groupBy { it.partitionKey == null }.toSortedMap()) {
                        item { DebugHint("${if (unknown) "来源分区未知" else "已知分区"} · ${rows.size} 条") }
                        items(rows) { row ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        settings = false
                                        selected = row.selectionKey
                                    }.testTag("network.row.${row.selectionKey}")
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(
                                    "${row.method}  ${row.statusCode ?: row.failureStage?.name ?: "失败"}  ·  ${row.durationMillis} ms",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (row.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                                Text(row.url, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                listOfNotNull(row.environmentId, row.partitionKey, row.mockRuleName?.let { "Mock · $it" })
                                    .takeIf { it.isNotEmpty() }
                                    ?.let { DebugHint(it.joinToString(" · ")) }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            if (record != null) {
                key(record.selectionKey) {
                    NetworkDetails(record, Modifier.weight(1f)) { selected = null }
                }
            }
        }
    }
}

private val NetworkRecord.selectionKey: String
    get() = "$startedAtMillis/$id/$logicalRequestId"

@Composable
private fun NetworkLimits(store: PersistentNetworkStore) {
    val count by store.recordLimit.collectAsState()
    val body by store.bodyLimitBytes.collectAsState()
    val disk by store.diskLimitBytes.collectAsState()
    var rows by rememberSaveable(count) { mutableStateOf(count.toString()) }
    var segment by rememberSaveable(body) { mutableStateOf(body.toString()) }
    var space by rememberSaveable(disk) { mutableStateOf(disk.toString()) }
    LimitField("记录条数", "count", rows) { rows = it }
    LimitField("单段正文字节数（$MIN_BODY_LIMIT_BYTES–$MAX_BODY_LIMIT_BYTES）", "body", segment) { segment = it }
    LimitField("磁盘字节数（至少 128）", "disk", space) { space = it }
    val valid =
        (rows.toIntOrNull() ?: 0) > 0 && (segment.toIntOrNull() ?: 0) in MIN_BODY_LIMIT_BYTES..MAX_BODY_LIMIT_BYTES &&
            (space.toLongOrNull() ?: 0L) >= 128
    TextButton({
        store.setLimits(rows.toInt(), segment.toInt(), space.toLong())
    }, Modifier.testTag("network.apply"), enabled = valid) { Text("保存限额") }
}

@Composable
private fun LimitField(
    label: String,
    id: String,
    value: String,
    change: (String) -> Unit,
) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth().testTag("network.limit.$id"), label = { Text(label) }, singleLine = true)
}

@Composable
private fun NetworkDetails(
    record: NetworkRecord,
    modifier: Modifier,
    close: () -> Unit,
) {
    val context = LocalContext.current
    val open = remember { mutableStateMapOf<String, Boolean>() }
    val request = parsedBody(record.requestBody, open["request"] == true)
    val response = parsedBody(record.responseBody, open["response"] == true)
    LazyColumn(
        modifier.testTag("network.detail"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            DebugSection {
                TextButton(close, Modifier.testTag("network.back")) { Text("返回列表") }
                Text("${record.method} ${record.url}", style = MaterialTheme.typography.titleMedium)
                Text("状态 ${record.statusCode ?: "无响应"} · ${record.durationMillis} ms")
                Text("环境 ${record.environmentId ?: "未知"} · 分区 ${record.partitionKey ?: "未知"}")
                Text("请求 ID ${record.logicalRequestId} · 尝试 ${record.attemptCount} 次 · 重试 ${record.retryCount} 次")
                record.mockRuleName?.let { Text("Mock · $it") }
                record.failureStage?.let { Text("失败阶段 · ${it.name}") }
                record.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                TextButton({
                    context
                        .getSystemService(
                            ClipboardManager::class.java,
                        )?.setPrimaryClip(ClipData.newPlainText("cURL", buildRedactedCurl(record)))
                }, Modifier.testTag("network.curl")) { Text("复制脱敏 cURL") }
            }
        }
        for ((label, headers) in listOf("请求头" to record.requestHeaders, "响应头" to record.responseHeaders)) {
            item { Text(label, style = MaterialTheme.typography.titleSmall) }
            if (headers.isEmpty()) item { Text("无") }
            items(headers) { Text("${it.name}: ${it.value}") }
        }
        if (record.redirectChain.isNotEmpty()) {
            item { Text("重定向链", style = MaterialTheme.typography.titleSmall) }
            items(record.redirectChain) { Text(it) }
        }
        body("请求正文", "request", record.requestBody, record.requestBodyTruncated, request, open)
        body("响应正文", "response", record.responseBody, record.responseBodyTruncated, response, open)
    }
}

@Composable
private fun parsedBody(
    raw: String?,
    expanded: Boolean,
): JsonElement? {
    val parsed by produceState<JsonElement?>(null, raw, expanded) {
        value =
            if (raw == null || !expanded) {
                null
            } else {
                withContext(Dispatchers.Default) {
                    if (raw.trimStart().firstOrNull() !in listOf('{', '[')) {
                        JsonPrimitive(raw)
                    } else {
                        try {
                            Json.parseToJsonElement(raw)
                        } catch (_: SerializationException) {
                            JsonPrimitive(raw)
                        }
                    }
                }
            }
    }
    return parsed
}

private fun LazyListScope.body(
    label: String,
    id: String,
    raw: String?,
    truncated: Boolean,
    parsed: JsonElement?,
    open: MutableMap<String, Boolean>,
) {
    item {
        TextButton({ open[id] = open[id] != true }, Modifier.testTag("network.$id"), enabled = raw != null) {
            Text(
                label +
                    when {
                        raw == null -> " · 无"
                        truncated -> " · 已截断"
                        open[id] == true -> " · 收起"
                        else -> " · 展开"
                    },
            )
        }
    }
    if (raw == null || open[id] != true) return
    when (parsed) {
        null -> item { Text("正在读取正文…") }
        is JsonPrimitive -> item { Text(parsed.content) }
        else -> nodes(parsed, id, 0, open)
    }
}

private fun LazyListScope.nodes(
    node: JsonElement,
    path: String,
    depth: Int,
    open: MutableMap<String, Boolean>,
) {
    val children =
        when (node) {
            is JsonObject -> node.entries.map { it.key to it.value }
            is JsonArray -> node.mapIndexed { index, value -> "[$index]" to value }
            else -> return
        }
    if (children.isEmpty()) item { Text(node.toString()) }
    children.forEachIndexed { index, (label, value) ->
        val id = "$path/$index"
        val container = value is JsonObject || value is JsonArray
        item {
            val indent = Modifier.padding(start = (depth.coerceAtMost(4) * 8).dp)
            if (container) {
                val size = if (value is JsonObject) value.size else (value as JsonArray).size
                TextButton({ open[id] = open[id] != true }, indent.testTag("network.node.$id")) { Text("$label ($size)") }
            } else {
                Text("$label: $value", indent)
            }
        }
        if (container && open[id] == true) nodes(value, id, depth + 1, open)
    }
}
