package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.debugkit.environment.CleanupCategory
import com.miniocean404.sdk.debugkit.environment.CleanupItem
import com.miniocean404.sdk.debugkit.environment.CleanupResult
import com.miniocean404.sdk.debugkit.environment.CleanupStatus
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.ManualCleanup
import com.miniocean404.sdk.debugkit.okhttp.NetworkRedaction
import com.miniocean404.sdk.infrastructure.storage.PartitionResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val categoryNames =
    mapOf(
        CleanupCategory.SESSION.id to "登录凭证",
        CleanupCategory.COOKIE.id to "Cookie",
        CleanupCategory.USER_DATA.id to "用户信息",
        CleanupCategory.DATABASE.id to "业务数据库",
        CleanupCategory.HTTP_CACHE.id to "HTTP 缓存",
        CleanupCategory.BUSINESS_CACHE.id to "业务缓存",
        CleanupCategory.MOCK.id to "Mock 规则",
        CleanupCategory.CAPTURE.id to "抓包记录",
    )

private val logout = setOf(CleanupCategory.SESSION.id, CleanupCategory.COOKIE.id)

private data class Confirmation(
    val config: DebugEnvironmentConfig,
    val items: List<CleanupItem>,
    val retry: Boolean = false,
)

@Composable
internal fun CleanupTool(session: DebugSession) {
    val context = LocalContext.current
    val activity = LocalDebugActivity.current
    val cleanup = remember(context, session) { ManualCleanup(context, session.storage) }
    val config by session.config.collectAsState()
    val notice by session.message.collectAsState()
    val recovery by session.recovery.collectAsState()
    val scope = rememberCoroutineScope()
    var inventory by remember(cleanup) { mutableStateOf(emptyList<CleanupItem>()) }
    var report by remember(cleanup) { mutableStateOf(emptyList<CleanupResult>()) }
    var currentKey by remember(session) { mutableStateOf<String?>(null) }
    var currentId by remember(session) { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    var chosenId by rememberSaveable { mutableStateOf<String?>(null) }
    var categories by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }

    LaunchedEffect(cleanup, config, refresh) {
        loading = true
        confirmation = null
        error = null
        try {
            report = cleanup.report()
            inventory = cleanup.inventory()
            if (config != null) {
                val snapshot = session.environmentStartup.await()
                currentKey = snapshot.partitionKey
                currentId = snapshot.environmentId
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            inventory = emptyList()
            error = "读取清理信息失败（${e.javaClass.simpleName}），请检查存储后刷新"
        } finally {
            loading = false
        }
    }

    val targetId = chosenId ?: currentId
    val inScope = inventory.filter { all || it.resource.environmentId == targetId }
    val canSelect = !working && !loading && config != null && recovery == null && currentKey != null
    val pending = confirmation
    ToolBackHandler(pending != null) { confirmation = null }
    val selectionScroll = rememberScrollState()
    val scrollState = if (pending == null) selectionScroll else rememberScrollState()
    HingeSafePane(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            (error ?: recovery ?: notice)?.let { Text(NetworkRedaction.text(it), Modifier.testTag("cleanup.message")) }
            if (pending != null) {
                DebugSection("确认清理范围") {
                    Text("已删除的数据无法恢复。", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
                    for (item in pending.items) {
                        CleanupResourceRow(item.resource.label(currentKey), item.description())
                    }
                    val restart = pending.items.any { it.affects(currentId, currentKey) }
                    if (restart) {
                        Text("涉及当前分区，应用将停写、关库并重启。未保存的内容可能丢失。", color = MaterialTheme.colorScheme.error)
                    }
                    DebugHint("保留地址、模式、协议、SN、偏好、共享资源和未选数据。未登记的资源不参与清理。")
                    Button(
                        onClick = {
                            confirmation = null
                            working = true
                            scope.launch {
                                try {
                                    cleanup.confirm(session, activity, pending.config, pending.items, pending.retry)
                                    refresh++
                                } catch (e: Exception) {
                                    if (e is CancellationException) throw e
                                    error = if (e is IllegalStateException) e.message else "提交失败（${e.javaClass.simpleName}），请检查存储"
                                } finally {
                                    working = false
                                }
                            }
                        },
                        enabled = canSelect,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("cleanup.confirm"),
                    ) { Text("确认清理") }
                    TextButton({ confirmation = null }, Modifier.testTag("cleanup.cancel")) { Text("取消") }
                }
            } else {
                if (report.isNotEmpty()) {
                    DebugSection {
                        Text("上次清理报告", Modifier.testTag("cleanup.report"), style = MaterialTheme.typography.titleMedium)
                        for (result in report) {
                            CleanupResourceRow(result.resource.label(currentKey), result.description())
                        }
                        val retryable =
                            report
                                .filter {
                                    it.status == CleanupStatus.FAILED || it.status == CleanupStatus.UNCONFIRMED ||
                                        it.status == CleanupStatus.NOT_STARTED
                                }.map { it.resource }
                                .toSet()
                        val retryItems = inventory.filter { it.resource in retryable }
                        if (retryable.isNotEmpty()) {
                            TextButton(
                                { config?.let { confirmation = Confirmation(it, retryItems, retry = true) } },
                                Modifier.testTag("cleanup.retry"),
                                enabled = canSelect && retryItems.isNotEmpty(),
                            ) { Text("预览重试未完成项") }
                        }
                    }
                }
                val environments =
                    (
                        session.presets.environments.keys + config?.customEnvironments.orEmpty().keys +
                            inventory.map { it.resource.environmentId }
                    ).filter { it != currentId }.sorted()
                DebugSection("清理范围") {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            !all && targetId == currentId,
                            {
                                all = false
                                chosenId = null
                            },
                            { Text("当前环境") },
                            Modifier.testTag("cleanup.current"),
                        )
                        FilterChip(all, { all = true }, { Text("全部环境") }, Modifier.testTag("cleanup.all"))
                        environments.forEach { id ->
                            val bytes = inventory.filter { it.resource.environmentId == id }.sumOf { it.bytes ?: 0L }
                            FilterChip(
                                !all && chosenId == id,
                                {
                                    all = false
                                    chosenId = id
                                },
                                { Text("${NetworkRedaction.text(id)} · $bytes B") },
                                Modifier.testTag("cleanup.env.${NetworkRedaction.text(id)}"),
                            )
                        }
                    }
                    DebugHint(
                        "${if (all) "全部环境" else NetworkRedaction.text(targetId.orEmpty())} · 已统计 ${inScope.sumOf { it.bytes ?: 0L }} B",
                    )
                }
                DebugSection("数据类别") {
                    val registered = inScope.groupBy { it.resource.category }
                    for ((id, title) in categoryNames) {
                        val rows = registered[id] ?: continue
                        val summary = "${rows.sumOf { it.bytes ?: 0L }} B · ${rows.size} 项"
                        DebugSwitchRow(
                            label = "$title · $summary",
                            checked = id in categories,
                            onCheckedChange = { checked -> categories = if (checked) categories + id else categories - id },
                            tag = "cleanup.category.$id",
                            enabled = canSelect,
                        )
                    }
                    for (item in inScope.filter { it.bytes == null }) {
                        CleanupResourceRow(item.resource.label(currentKey), item.description())
                    }
                    val missing = categoryNames.filterKeys { it !in registered }.values
                    if (missing.isNotEmpty()) DebugHint("未登记，清理时保留：${missing.joinToString("、")}")
                }
                DebugSection {
                    val selected = inScope.filter { it.resource.category in categories }
                    Button(
                        { config?.let { confirmation = Confirmation(it, selected) } },
                        Modifier.testTag("cleanup.preview"),
                        enabled = canSelect && selected.isNotEmpty(),
                    ) { Text("预览清理范围") }
                    val signOut = inScope.filter { it.resource.category in logout }
                    TextButton(
                        { config?.let { confirmation = Confirmation(it, signOut) } },
                        Modifier.testTag("cleanup.logout"),
                        enabled = canSelect && signOut.isNotEmpty(),
                    ) { Text("仅退出登录") }
                    TextButton({ refresh++ }, Modifier.testTag("cleanup.refresh"), enabled = !working && !loading) { Text("刷新占用和报告") }
                }
            }
        }
    }
}

@Composable
private fun CleanupResourceRow(
    label: String,
    detail: String,
) {
    Column {
        Text(NetworkRedaction.text(label), style = MaterialTheme.typography.bodyMedium)
        DebugHint(NetworkRedaction.text(detail))
    }
}

private fun PartitionResource.label(currentKey: String?): String {
    if (category == CleanupCategory.MOCK.id) return "$environmentId · 环境共用的 Mock 规则"
    val partition = if (partitionKey == currentKey) "当前分区" else "其他或历史分区"
    return "$environmentId · $partition $partitionKey · ${categoryNames[category] ?: category} · $logicalId"
}

private fun CleanupItem.description(): String =
    when {
        measurementFailure != null -> "统计失败（$measurementFailure），本次保留"
        bytes == null -> "未管理，保留"
        else -> "$bytes B"
    }

private fun CleanupResult.description(): String =
    when (status) {
        CleanupStatus.NOT_STARTED -> "未执行"
        CleanupStatus.UNCONFIRMED -> "已中断，结果未确认，请核对后重试"
        CleanupStatus.CLEARED -> "已清理"
        CleanupStatus.UNMANAGED -> "未管理，已保留"
        CleanupStatus.FAILED -> failure ?: "失败"
    }
