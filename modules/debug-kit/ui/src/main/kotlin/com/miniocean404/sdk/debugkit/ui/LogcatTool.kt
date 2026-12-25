package com.miniocean404.sdk.debugkit.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.debugkit.core.logcat.LogSnapshot
import com.miniocean404.sdk.debugkit.core.logcat.readProcessLogs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class LogOptions(
    val limit: String = "1000",
    val seconds: String = "3",
    val interval: String = "2",
    val auto: Boolean = false,
    val level: String = "",
    val tag: String = "",
    val keyword: String = "",
) {
    val valid: Boolean get() =
        (limit.isEmpty() || (limit.toIntOrNull() ?: 0) > 0) &&
            (seconds.toIntOrNull() ?: 0) > 0 && (interval.toIntOrNull() ?: 0) > 0 &&
            level in listOf("", "V", "D", "I", "W", "E", "F", "A")
}

private val sensitive = Regex("""(?i)authorization|bearer\s|cookie|token|password|secret|api[-_]?key""")

@Composable
internal fun LogcatTool(serials: Set<String>) {
    val context = LocalContext.current
    val lifecycle = LocalView.current.findViewTreeLifecycleOwner()?.lifecycle
    val scope = rememberCoroutineScope()
    val lock = remember { Mutex() }
    var applied by remember { mutableStateOf<LogOptions?>(null) }
    var draft by remember { mutableStateOf(LogOptions()) }
    var result by remember(serials) { mutableStateOf(LogSnapshot(emptyList(), "正在读取")) }
    var error by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var sharing by remember(serials) { mutableStateOf<String?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    ToolBackHandler(sharing != null || settings) {
        if (sharing != null) sharing = null else settings = false
    }
    LaunchedEffect(Unit) {
        DebugUiPreferences.load("logcat", "{}", { raw ->
            Json.decodeFromString<LogOptions>(raw).also { require(it.valid) }
        }) { options ->
            draft = options
            applied = options
        }
    }
    LaunchedEffect(applied, revision, serials, lifecycle) {
        val options = applied ?: return@LaunchedEffect
        lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                result =
                    lock.withLock {
                        readProcessLogs(
                            options.limit.toIntOrNull(),
                            options.seconds.toInt(),
                            options.level,
                            options.tag,
                            options.keyword,
                            serials,
                        )
                    }
                if (options.auto) delay(options.interval.toLong() * 1000)
            } while (options.auto)
        }
    }
    val shareBody = sharing
    if (shareBody != null) {
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            item {
                DebugSection("分享本页日志？") {
                    Text("本页内容将发送给你选择的应用。请确认其中没有个人信息或凭证。")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ sharing = null }, Modifier.testTag("logcat.cancel")) { Text("取消") }
                        Button({
                            val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareBody)
                            try {
                                context.startActivity(Intent.createChooser(intent, "分享日志").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                error = ""
                            } catch (_: ActivityNotFoundException) {
                                error = "没有可接收日志的应用，请使用复制本页。"
                            }
                            sharing = null
                        }, Modifier.testTag("logcat.confirm")) { Text("分享") }
                    }
                }
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageSize = if (classifyWindowSize(maxWidth, maxHeight).widthClass == WindowWidthClass.Compact) 20 else 40
        val lastPage = ((result.lines.size - 1) / pageSize).coerceAtLeast(0)
        val index = page.coerceAtMost(lastPage)
        val rows = result.lines.drop(index * pageSize).take(pageSize)
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("logcat.list"),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                DebugSection {
                    Text(
                        "当前进程 · ${result.lines.size} 条",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (result.status.isNotEmpty()) DebugHint(result.status)
                    Field("搜索关键词", draft.keyword, "keyword") { draft = draft.copy(keyword = it) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({
                            val next = draft
                            saving = true
                            scope.launch {
                                try {
                                    if (!DebugUiPreferences.write(
                                            "logcat",
                                            Json.encodeToString(LogOptions.serializer(), next),
                                        )
                                    ) {
                                        return@launch
                                    }
                                    error = ""
                                    page = 0
                                    applied = next
                                    revision++
                                    settings = false
                                } finally {
                                    saving = false
                                }
                            }
                        }, Modifier.testTag("logcat.refresh"), enabled = applied != null && draft.valid && !saving) {
                            Text(if (draft == applied) "刷新" else "应用并刷新")
                        }
                        TextButton({ settings = !settings }, Modifier.testTag("logcat.settings")) {
                            Text(if (settings) "收起设置" else "筛选与设置")
                        }
                    }
                    if (settings) {
                        HorizontalDivider()
                        Field("级别（V/D/I/W/E/F/A，留空全部）", draft.level, "level") { draft = draft.copy(level = it.uppercase()) }
                        Field("Tag", draft.tag, "tag") { draft = draft.copy(tag = it) }
                        Field("条数（留空不限）", draft.limit, "limit") { draft = draft.copy(limit = it) }
                        Field("超时（秒）", draft.seconds, "timeout") { draft = draft.copy(seconds = it) }
                        DebugSwitchRow("自动刷新", draft.auto, { draft = draft.copy(auto = it) }, "logcat.auto")
                        Field("自动刷新间隔（秒）", draft.interval, "interval") { draft = draft.copy(interval = it) }
                    }
                    if (!draft.valid) {
                        Text("请检查筛选与设置。条数可留空，时间与条数须为正整数，级别须使用列出的字母。", color = MaterialTheme.colorScheme.error)
                    }
                    applied?.let { options ->
                        val active =
                            listOfNotNull(
                                options.level.takeIf { it.isNotBlank() }?.let { "级别 $it" },
                                options.tag.takeIf { it.isNotBlank() }?.let { "Tag $it" },
                                "每 ${options.interval} 秒刷新".takeIf { options.auto },
                            )
                        if (active.isNotEmpty()) DebugHint(active.joinToString(" · "))
                    }
                }
            }
            items(rows) { line ->
                val delimiter = line.indexOf(": ")
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (delimiter > 0 && delimiter + 2 < line.length) {
                        DebugHint(line.substring(0, delimiter))
                        Text(line.substring(delimiter + 2), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider()
            }
            item {
                DebugSection {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton({
                            page = index - 1
                            scope.launch { listState.scrollToItem(0) }
                        }, Modifier.testTag("logcat.prev"), enabled = index > 0) { Text("上一页") }
                        DebugHint("${index + 1} / ${lastPage + 1}", Modifier.align(Alignment.CenterVertically))
                        TextButton({
                            page = index + 1
                            scope.launch { listState.scrollToItem(0) }
                        }, Modifier.testTag("logcat.next"), enabled = index < lastPage) { Text("下一页") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({
                            context
                                .getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("Logcat", rows.joinToString("\n")))
                        }, Modifier.testTag("logcat.copy"), enabled = rows.isNotEmpty()) { Text("复制本页") }
                        TextButton({
                            val body = rows.joinToString("\n")
                            if (sensitive.containsMatchIn(body) || serials.any { it.isNotEmpty() && it in body }) {
                                error = "本页含疑似敏感信息，无法分享"
                            } else {
                                error = ""
                                sharing = body
                            }
                        }, Modifier.testTag("logcat.share"), enabled = rows.isNotEmpty()) { Text("分享本页") }
                    }
                    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    id: String,
    change: (String) -> Unit,
) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth().testTag("logcat.$id"), label = { Text(label) }, singleLine = true)
}
