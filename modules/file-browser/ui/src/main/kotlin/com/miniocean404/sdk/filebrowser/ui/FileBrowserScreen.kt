package com.miniocean404.sdk.filebrowser.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.adaptive.WindowHeightClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.filebrowser.FileEntry
import kotlinx.coroutines.launch

@Composable
public fun FileBrowserScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialTreeUri: Uri? = null,
    onOpenFile: ((FileEntry) -> Unit)? = null,
) {
    val context = LocalContext.current
    val app = context.applicationContext
    val state = retain(initialTreeUri) { BrowserState(app) }
    val scope = rememberCoroutineScope()
    var tree by rememberSaveable(initialTreeUri) { mutableStateOf(initialTreeUri) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                if (uri == tree) scope.launch { state.select(uri) } else tree = uri
            }
        }

    fun choose() {
        try {
            picker.launch(null)
        } catch (e: ActivityNotFoundException) {
            state.error = "未找到系统文件选择器，请启用系统文件应用"
        }
    }

    fun open(entry: FileEntry) {
        when {
            entry.isDirectory -> {
                state.show(Page.Folder, entry)
            }

            onOpenFile != null -> {
                onOpenFile(entry)
            }

            else -> {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(entry.uri, entry.mimeType)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    )
                } catch (e: ActivityNotFoundException) {
                    state.error = "没有可打开此类型文件的应用"
                } catch (e: SecurityException) {
                    state.error = "文件不可访问，请重新选择目录"
                }
            }
        }
    }
    LaunchedEffect(tree) {
        tree?.let { if (it != state.selectedTree) state.select(it) }
    }
    LaunchedEffect(state.location, state.page, state.revision) { state.load() }
    LaunchedEffect(
        state.files,
        state.page,
        state.query,
        state.category,
        state.sort,
        state.descending,
        state.documentType,
        state.favorites,
    ) { state.filter() }
    val back = { state.back(onBack) }
    BackHandler(onBack = back)
    var newFolder by rememberSaveable { mutableStateOf(false) }
    val home = state.page == Page.Home
    val search = state.page == Page.Search
    val colors = MaterialTheme.colorScheme
    val background = if (home) colors.surfaceContainerLow else colors.surface
    HingeSafePane(
        modifier
            .fillMaxSize()
            .testTag("file_browser")
            .background(background)
            .safeDrawingPadding(),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val size = classifyWindowSize(maxWidth, maxHeight)
            val compactHeight = size.heightClass == WindowHeightClass.Compact
            val dock = !search && !compactHeight
            Column(Modifier.fillMaxSize()) {
                BrowserHeader(state, compactHeight, back, ::choose) { newFolder = true }
                val alignment = if (home || state.searchHints) Alignment.TopCenter else Alignment.Center
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = alignment) {
                    when {
                        state.searchHints -> SearchHints(state)
                        home -> BrowserHome(state, size.widthClass, ::choose, dock)
                        state.loading -> CircularProgressIndicator()
                        state.root == null -> Button(onClick = ::choose, modifier = Modifier.testTag("file_grant")) { Text("选择文件夹") }
                        else -> FileResults(state, ::open, { scope.launch { state.favorite(it) } }, dock)
                    }
                }
            }
            if (dock) BrowserDock(state, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        }
    }
    if (newFolder) {
        FolderDialog(state.creating, { newFolder = false }) { name ->
            scope.launch {
                state.create(name)
                if (state.error == null) newFolder = false
            }
        }
    }
    state.error?.let { reason ->
        AlertDialog(
            onDismissRequest = { state.error = null },
            title = { Text("操作失败") },
            text = { Text(reason) },
            confirmButton = { TextButton(onClick = { state.error = null }) { Text("知道了") } },
        )
    }
}

@Composable
private fun FolderDialog(
    creating: Boolean,
    dismiss: () -> Unit,
    create: (String) -> Unit,
) {
    val label = "新建文件夹"
    val focus = remember { FocusRequester() }
    var name by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(label, TextRange(0, label.length)))
    }
    Dialog(onDismissRequest = { if (!creating) dismiss() }) {
        Surface(Modifier.semantics { testTagsAsResourceId = true }, shape = RoundedCornerShape(26.dp)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    enabled = !creating,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("file_folder_name"),
                )
                LaunchedEffect(focus) { focus.requestFocus() }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = dismiss,
                        modifier = Modifier.weight(1f),
                        enabled = !creating,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    ) { Text("取消") }
                    Button(
                        onClick = { create(name.text) },
                        enabled = name.text.isNotBlank() && !creating,
                        modifier = Modifier.weight(1f).testTag("file_create_confirm"),
                    ) { Text("确定") }
                }
            }
        }
    }
}
