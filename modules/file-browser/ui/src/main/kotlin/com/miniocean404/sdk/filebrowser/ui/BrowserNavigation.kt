package com.miniocean404.sdk.filebrowser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.filebrowser.FileCategory
import com.miniocean404.sdk.filebrowser.FileSort

@Composable
internal fun BrowserHeader(
    state: BrowserState,
    compact: Boolean,
    back: () -> Unit,
    choose: () -> Unit,
    create: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
        if (state.page == Page.Search) {
            val focus = remember { FocusRequester() }
            TextField(
                value = state.query,
                onValueChange = { state.query = it },
                placeholder = { Text("搜索文件") },
                singleLine = true,
                modifier = Modifier.weight(1f).focusRequester(focus).testTag("file_query"),
                shape = CircleShape,
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
            state.category?.let { filter ->
                FilterChip(selected = true, onClick = { state.category = null }, label = { Text(filter.title + " ×") })
            }
        } else {
            if (compact) {
                Text(state.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { state.show(Page.Search) }) { Icon(Icons.Default.Search, "搜索") }
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (state.directory?.canCreate == true) {
                IconButton(onClick = create, modifier = Modifier.testTag("file_create")) { Icon(Icons.Default.CreateNewFolder, "新建文件夹") }
            }
            if (state.page != Page.Home) SortMenu(state)
            Box {
                var expanded by remember { mutableStateOf(false) }
                IconButton(onClick = { expanded = true }) { Icon(Icons.Default.MoreVert, "更多") }
                DropdownMenu(expanded, { expanded = false }) {
                    DropdownMenuItem(text = { Text("选择文件夹") }, onClick = {
                        expanded = false
                        choose()
                    })
                    DropdownMenuItem(text = { Text("刷新") }, onClick = {
                        expanded = false
                        state.refresh()
                    })
                    if (compact) {
                        for (page in listOf(Page.Recent, Page.Home)) {
                            DropdownMenuItem(text = { Text(page.title) }, onClick = {
                                expanded = false
                                state.show(page)
                            })
                        }
                    }
                }
            }
        }
    }
    if (!compact && state.page != Page.Search) {
        Text(state.title, Modifier.padding(start = 24.dp, top = 8.dp, bottom = 12.dp), fontSize = 30.sp)
    }
    state.directory?.let { folder ->
        val scroll = rememberScrollState()
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (item in folder.parents + folder) {
                FilterChip(
                    selected = item == folder,
                    onClick = { state.show(Page.Folder, item) },
                    label = { Text(item.name) },
                    shape = CircleShape,
                )
            }
        }
        LaunchedEffect(folder, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    }
    if (state.category == FileCategory.Documents) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DocumentType.entries.forEach { type ->
                FilterChip(state.documentType == type, { state.documentType = type }, { Text(type.label) }, shape = CircleShape)
            }
        }
    }
}

@Composable
private fun SortMenu(state: BrowserState) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag("file_sort")) { Icon(Icons.Default.Tune, "视图与排序") }
        DropdownMenu(expanded, { expanded = false }) {
            @Composable
            fun option(
                label: String,
                selected: Boolean,
                select: () -> Unit,
            ) {
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = { if (selected) Icon(Icons.Default.Check, "已选") },
                    onClick = {
                        select()
                        expanded = false
                    },
                )
            }
            option("宫格", state.grid) { state.grid = true }
            option("列表", !state.grid) { state.grid = false }
            HorizontalDivider()
            for (sort in FileSort.entries) {
                val label =
                    when (sort) {
                        FileSort.Name -> "文件名称"
                        FileSort.Size -> "文件大小"
                        FileSort.Modified -> "修改时间"
                        FileSort.Type -> "文件类型"
                    }
                option(label, state.sort == sort) { state.sort = sort }
            }
            HorizontalDivider()
            option("正序", !state.descending) { state.descending = false }
            option("倒序", state.descending) { state.descending = true }
        }
    }
}

@Composable
internal fun BrowserDock(
    state: BrowserState,
    modifier: Modifier,
) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = CircleShape, shadowElevation = 8.dp) {
            Row(Modifier.padding(4.dp)) {
                for (page in listOf(Page.Recent, Page.Home)) {
                    val selected = if (page == Page.Recent) state.page == page else state.page != Page.Recent
                    val color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
                    Column(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(color)
                                .clickable(role = Role.Tab) { state.show(page) }
                                .testTag("file_tab_$page")
                                .padding(horizontal = 28.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(if (page == Page.Home) Icons.Default.Folder else Icons.Default.History, null, Modifier.size(21.dp))
                        Text(page.title, fontSize = 11.sp)
                    }
                }
            }
        }
        Surface(shape = CircleShape, shadowElevation = 8.dp) {
            IconButton(onClick = { state.show(Page.Search) }, modifier = Modifier.size(56.dp).testTag("file_search")) {
                Icon(Icons.Default.Search, "搜索")
            }
        }
    }
}

@Composable
internal fun BrowserHome(
    state: BrowserState,
    width: WindowWidthClass,
    choose: () -> Unit,
    dock: Boolean,
) {
    val columns =
        when (width) {
            WindowWidthClass.Compact -> 2
            WindowWidthClass.Medium -> 3
            WindowWidthClass.Expanded -> 6
        }
    val types = FileCategory.entries.take(6)
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(
                rememberScrollState(),
            ).padding(horizontal = 12.dp)
            .padding(bottom = if (dock) 96.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        types.chunked(columns).forEach { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { type ->
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
                        HomeItem(type.title, type.icon, type.tint) { state.show(Page.Category, filter = type) }
                    }
                }
            }
        }
        Surface(shape = RoundedCornerShape(20.dp)) {
            Column {
                HomeItem("下载", Icons.Outlined.Download) { state.show(Page.Category, filter = FileCategory.Downloads) }
                HomeItem("收藏", Icons.Outlined.FavoriteBorder) { state.show(Page.Favorites) }
            }
        }
        Surface(Modifier.testTag("file_grant"), shape = RoundedCornerShape(20.dp)) {
            HomeItem(state.root?.name ?: "选择文件夹", if (state.root == null) Icons.Outlined.FolderOpen else Icons.Outlined.PhoneAndroid) {
                val folder = state.root
                if (folder == null) choose() else state.show(Page.Folder, folder)
            }
        }
        Text("来源", Modifier.padding(start = 12.dp, top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        Surface(shape = RoundedCornerShape(20.dp)) {
            Column {
                FileCategory.entries.takeLast(3).forEach { type ->
                    HomeItem(type.title, type.icon, type.tint) { state.show(Page.Category, filter = type) }
                }
            }
        }
    }
}

@Composable
private fun HomeItem(
    label: String,
    icon: ImageVector,
    tint: Color? = null,
    click: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(onClick = click)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tint == null) {
            Icon(icon, null)
        } else {
            Icon(icon, null, Modifier.background(tint, RoundedCornerShape(9.dp)).padding(5.dp).size(19.dp), tint = Color.White)
        }
        Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (tint == null) Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
internal fun SearchHints(state: BrowserState) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((label, group) in listOf("按类型查找" to FileCategory.entries.take(7), "按来源查找" to FileCategory.entries.drop(7))) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            group.chunked(3).forEach { row ->
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { type ->
                        FilterChip(false, { state.category = type }, { Text(type.title) }, shape = CircleShape)
                    }
                }
            }
        }
    }
}

internal val FileCategory.icon: ImageVector get() =
    when (this) {
        FileCategory.Documents -> Icons.Default.Description
        FileCategory.Images -> Icons.Default.Image
        FileCategory.Videos -> Icons.Default.Videocam
        FileCategory.Audio -> Icons.Default.MusicNote
        FileCategory.Archives -> Icons.Default.FolderZip
        FileCategory.Packages -> Icons.Default.Android
        FileCategory.Camera -> Icons.Default.CameraAlt
        FileCategory.Screenshots -> Icons.Default.Screenshot
        FileCategory.Recordings -> Icons.Default.Mic
        else -> Icons.Default.Folder
    }

internal val FileCategory.tint: Color get() =
    when (this) {
        FileCategory.Documents, FileCategory.Folders -> Color(0xFFF2BB40)
        FileCategory.Images, FileCategory.Videos, FileCategory.Screenshots -> Color(0xFF7864E8)
        FileCategory.Audio -> Color(0xFFE65241)
        FileCategory.Archives -> Color(0xFF5182EF)
        FileCategory.Packages -> Color(0xFF68C64F)
        else -> Color(0xFF939DAC)
    }
