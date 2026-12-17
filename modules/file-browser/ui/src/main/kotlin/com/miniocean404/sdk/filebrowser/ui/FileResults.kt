package com.miniocean404.sdk.filebrowser.ui

import android.text.format.Formatter
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.miniocean404.sdk.filebrowser.FileCategory
import com.miniocean404.sdk.filebrowser.FileEntry
import java.text.DateFormat
import java.util.Date

@Composable
internal fun FileResults(
    state: BrowserState,
    open: (FileEntry) -> Unit,
    favorite: (FileEntry) -> Unit,
    dock: Boolean,
) {
    val groups = state.groups
    if (groups.isEmpty()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Folder, null, Modifier.size(58.dp), tint = MaterialTheme.colorScheme.outlineVariant)
            Text("没有文件", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val grid = state.grid
    val photos = grid && state.category == FileCategory.Images
    key(state.page, state.directory, state.category) {
        var collapsed by rememberSaveable { mutableStateOf(listOf<String>()) }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (grid) 78.dp else 340.dp),
            modifier = Modifier.fillMaxSize().testTag("file_results"),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = if (dock) 96.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(if (photos) 4.dp else 10.dp),
        ) {
            groups.forEach { (label, group) ->
                if (label.isNotEmpty()) {
                    item(key = label, span = { GridItemSpan(maxLineSpan) }) {
                        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "$label  |  ${group.size} 项",
                                Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                            IconButton(onClick = { collapsed = if (label in collapsed) collapsed - label else collapsed + label }) {
                                if (label in collapsed) Icon(Icons.Outlined.ExpandMore, "展开") else Icon(Icons.Outlined.ExpandLess, "收起")
                            }
                        }
                    }
                }
                if (label !in collapsed) {
                    items(group, key = { it.uri.toString() }) { entry ->
                        val selected = entry.uri.toString() in state.favorites
                        val action = if (selected) "取消收藏" else "收藏"
                        val item =
                            Modifier.clip(RoundedCornerShape(8.dp)).combinedClickable(
                                onClick = { open(entry) },
                                onLongClickLabel = action,
                                onLongClick = { favorite(entry) },
                            )
                        if (grid) {
                            Column(item, horizontalAlignment = Alignment.CenterHorizontally) {
                                FileIcon(entry, if (photos) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.size(54.dp))
                                if (!photos) FileTitle(entry, true)
                                if (selected) {
                                    Icon(
                                        Icons.Default.Favorite,
                                        "已收藏",
                                        Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        } else {
                            Row(item.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                FileIcon(entry, Modifier.size(42.dp))
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { FileTitle(entry, false) }
                                IconButton(onClick = { favorite(entry) }) {
                                    Icon(if (selected) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder, action)
                                }
                                if (entry.isDirectory) Icon(Icons.Outlined.ChevronRight, null)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileTitle(
    entry: FileEntry,
    grid: Boolean,
) {
    val context = LocalContext.current
    val details =
        remember(entry, grid, context) {
            listOfNotNull(
                if (grid) null else entry.modifiedMillis?.let { DateFormat.getDateInstance(DateFormat.SHORT).format(Date(it)) },
                if (entry.isDirectory) null else entry.sizeBytes?.let { Formatter.formatShortFileSize(context, it) },
                if (grid) entry.parents.lastOrNull()?.name else null,
            ).joinToString(if (grid) "\n" else "  |  ")
        }
    val align = if (grid) TextAlign.Center else TextAlign.Start
    Text(entry.name, fontSize = if (grid) 13.sp else 16.sp, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (details.isNotEmpty()) {
        Text(
            details,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FileIcon(
    entry: FileEntry,
    modifier: Modifier,
) {
    val type = FileCategory.entries.take(7).firstOrNull { it.accepts(entry) } ?: FileCategory.Documents
    if (type == FileCategory.Images) {
        AsyncImage(
            model = entry.uri,
            contentDescription = entry.name,
            modifier = modifier.clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop,
        )
    } else {
        Icon(type.icon, null, modifier, tint = type.tint)
    }
}
