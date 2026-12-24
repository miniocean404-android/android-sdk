package com.miniocean404.sdk.debugkit.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageSize = if (classifyWindowSize(maxWidth, maxHeight).widthClass == WindowWidthClass.Compact) 20 else 40
        val lastPage = ((result.lines.size - 1) / pageSize).coerceAtLeast(0)
        val index = page.coerceAtMost(lastPage)
        val rows = result.lines.drop(index * pageSize).take(pageSize)
        LazyColumn(Modifier.fillMaxSize().padding(8.dp).testTag("logcat.list")) {
            item {
                Field("条数（留空不限）", draft.limit, "limit") { draft = draft.copy(limit = it) }
                Field("超时（秒）", draft.seconds, "timeout") { draft = draft.copy(seconds = it) }
                Field("自动刷新间隔（秒）", draft.interval, "interval") { draft = draft.copy(interval = it) }
                Field("级别（V/D/I/W/E/F/A，留空全部）", draft.level, "level") { draft = draft.copy(level = it.uppercase()) }
                Field("Tag", draft.tag, "tag") { draft = draft.copy(tag = it) }
                Field("关键词", draft.keyword, "keyword") { draft = draft.copy(keyword = it) }
                FilterChip(draft.auto, { draft = draft.copy(auto = !draft.auto) }, { Text("自动刷新") }, Modifier.testTag("logcat.auto"))
                Button({
                    val next = draft
                    saving = true
                    scope.launch {
                        try {
                            if (!DebugUiPreferences.write("logcat", Json.encodeToString(LogOptions.serializer(), next))) return@launch
                            error = ""
                            page = 0
                            applied = next
                            revision++
                        } finally {
                            saving = false
                        }
                    }
                }, Modifier.testTag("logcat.refresh"), enabled = draft.valid && !saving) { Text("应用并刷新") }
                Text(error.ifEmpty { result.status.ifEmpty { "共 ${result.lines.size} 条" } })
                Row {
                    TextButton({ page = index - 1 }, Modifier.testTag("logcat.prev"), enabled = index > 0) { Text("上一页") }
                    Text("${index + 1}/${lastPage + 1}")
                    TextButton({ page = index + 1 }, Modifier.testTag("logcat.next"), enabled = index < lastPage) { Text("下一页") }
                }
                Row {
                    TextButton({
                        context
                            .getSystemService(
                                ClipboardManager::class.java,
                            )?.setPrimaryClip(ClipData.newPlainText("Logcat", rows.joinToString("\n")))
                    }, Modifier.testTag("logcat.copy"), enabled = rows.isNotEmpty()) { Text("复制本页") }
                    TextButton({
                        val body = rows.joinToString("\n")
                        if (sensitive.containsMatchIn(body) || serials.any { it.isNotEmpty() && it in body }) {
                            error = "本页含疑似敏感信息，无法分享"
                        } else {
                            sharing = body
                        }
                    }, Modifier.testTag("logcat.share"), enabled = rows.isNotEmpty()) { Text("分享本页") }
                }
            }
            items(rows) { Text(it) }
        }
    }
    sharing?.let { body ->
        AlertDialog(
            onDismissRequest = { sharing = null },
            title = { Text("确认分享本页日志？") },
            text = { Text("请确认本页没有个人信息或凭证。") },
            confirmButton = {
                TextButton({
                    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body)
                    context.startActivity(Intent.createChooser(intent, "分享日志").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    sharing = null
                }, Modifier.testTag("logcat.confirm")) { Text("分享") }
            },
            dismissButton = { TextButton({ sharing = null }, Modifier.testTag("logcat.cancel")) { Text("取消") } },
        )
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
