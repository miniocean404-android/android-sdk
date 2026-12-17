package com.miniocean404.sdk.qrcode.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.qrcode.ScanCode
import com.miniocean404.sdk.qrcode.ScanContent
import com.miniocean404.sdk.qrcode.ScanEngine
import com.miniocean404.sdk.qrcode.content
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

@Composable
internal fun ScannerHistory(
    settings: Settings,
    engines: List<ScanEngine>,
    engine: ScanEngine,
    sources: List<ScanSource>,
    source: ScanSource,
    onBack: () -> Unit,
    onAction: ((ScanCode, ScanAction) -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val codes = remember(settings.history) { settings.codes() }
    var selected by remember { mutableStateOf<ScanCode?>(null) }
    var clear by remember { mutableStateOf(false) }

    fun save(block: suspend () -> Unit) {
        scope.launch {
            try {
                withContext(NonCancellable) { block() }
            } catch (_: IOException) {
                context.notice("无法保存更改，请检查可用空间")
            }
        }
    }

    BackHandler {
        if (selected != null) selected = null else onBack()
    }
    Surface(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.systemBarsPadding().padding(horizontal = 16.dp).testTag("qrcode_scan_history_page")) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack, Modifier.testTag("qrcode_scan_history_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                    Text("扫码设置与历史", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                Section("采集")
                sources.forEach { value ->
                    Choice(value.title, "source_${value.id}", value == source) {
                        save { ScannerPreferences.selectSource(context, value.id) }
                    }
                }
                Section("识别")
                engines.forEach { value ->
                    Choice(value.title, "engine_${value.id}", value == engine) {
                        save { ScannerPreferences.select(context, value.id) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("保存扫码历史", Modifier.weight(1f))
                    Switch(
                        checked = settings.historyEnabled,
                        onCheckedChange = { save { ScannerPreferences.enableHistory(context, it) } },
                        modifier = Modifier.testTag("qrcode_scan_history_enabled"),
                    )
                }
                Text("记录仅保存在本机，可能包含 Wi-Fi 密码等敏感信息。", fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("历史记录", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    TextButton({ clear = true }, Modifier.testTag("qrcode_scan_history_clear"), enabled = codes.isNotEmpty()) {
                        Text("清空")
                    }
                }
                if (codes.isEmpty()) Text("暂无记录", fontSize = 14.sp)
            }
            items(codes.size) { position ->
                val index = codes.lastIndex - position
                val code = codes[index]
                val content = remember(code) { code.content }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (content is ScanContent.Wifi) "Wi-Fi  ${content.ssid}" else code.text,
                        Modifier
                            .weight(1f)
                            .testTag("qrcode_scan_history_item_$index")
                            .clickable { selected = code }
                            .padding(vertical = 14.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(
                        onClick = { save { ScannerPreferences.remove(context, index) } },
                        modifier = Modifier.testTag("qrcode_scan_history_delete_$index"),
                    ) { Icon(Icons.Outlined.Delete, "删除记录") }
                }
            }
        }
        selected?.let { code ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(.6f)).systemBarsPadding(), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().clickable { selected = null })
                CodePanel(code, { selected = null }, onAction)
            }
        }
    }
    if (clear) {
        AlertDialog(
            onDismissRequest = { clear = false },
            title = { Text("清空全部扫码历史？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        clear = false
                        save { ScannerPreferences.remove(context, null) }
                    },
                    modifier = Modifier.testTag("qrcode_scan_history_confirm"),
                ) { Text("清空") }
            },
            dismissButton = { TextButton({ clear = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(title, Modifier.padding(top = 16.dp), fontWeight = FontWeight.Bold)
}

@Composable
private fun Choice(
    title: String,
    tag: String,
    checked: Boolean,
    choose: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .testTag("qrcode_scan_$tag")
            .selectable(selected = checked, role = Role.RadioButton, onClick = choose)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = checked, onClick = null)
        Text(title, Modifier.padding(start = 12.dp))
    }
}
