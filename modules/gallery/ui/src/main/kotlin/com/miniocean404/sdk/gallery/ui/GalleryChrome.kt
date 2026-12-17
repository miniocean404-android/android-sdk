package com.miniocean404.sdk.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.gallery.GalleryFilter
import com.miniocean404.sdk.gallery.GalleryMedia
import com.miniocean404.sdk.gallery.GalleryOptions

internal val GalleryGreen = Color(0xFF58BE6B)
private val GalleryInk = Color(0xFF1A1A1A)

@Composable
internal fun GalleryHeader(
    title: String,
    expanded: Boolean,
    fullscreen: Boolean,
    onClose: () -> Unit,
    onAlbums: () -> Unit,
    onExpand: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = if (fullscreen) 48.dp else 64.dp).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClose, Modifier.align(Alignment.CenterStart).testTag("gallery_close")) {
            Icon(painterResource(R.drawable.sdk_gallery_close), "关闭相册", tint = GalleryInk)
        }
        Text(
            title,
            Modifier.padding(horizontal = if (fullscreen) 48.dp else 88.dp).clickable(onClick = onAlbums).padding(vertical = 10.dp),
            color = GalleryInk,
            fontSize = 17.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
            IconButton(onAlbums, Modifier.width(40.dp).testTag("gallery_albums")) {
                Icon(
                    painterResource(if (expanded) R.drawable.sdk_gallery_albums_open else R.drawable.sdk_gallery_albums),
                    if (expanded) "收起相册" else "切换相册",
                    tint = GalleryInk,
                )
            }
            if (!fullscreen) {
                IconButton(onExpand, Modifier.width(40.dp).testTag("gallery_expand"), enabled = !expanded) {
                    Icon(painterResource(R.drawable.sdk_gallery_expand), "展开全屏", tint = if (expanded) Color(0xFFB2B2B2) else GalleryInk)
                }
            }
        }
    }
}

@Composable
internal fun GalleryFilters(
    allowVideos: Boolean,
    filter: GalleryFilter,
    onFilter: (GalleryFilter) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .horizontalScroll(rememberScrollState())
            .width(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GalleryFilter.entries.forEach { type ->
            if (type == GalleryFilter.Videos && !allowVideos) return@forEach
            val active = filter == type
            Text(
                when (type) {
                    GalleryFilter.All -> "全部"
                    GalleryFilter.Photos -> "照片"
                    GalleryFilter.Videos -> "视频"
                    GalleryFilter.Live -> "实况图"
                    GalleryFilter.Fullscreen -> "全屏图"
                },
                Modifier
                    .weight(1f)
                    .testTag("gallery_filter_$type")
                    .clip(CircleShape)
                    .background(if (active) Color(0xFF242424) else Color(0xFFF3F3F3))
                    .selectable(active, role = Role.Tab) { onFilter(type) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                color = if (active) Color.White else GalleryInk,
                textAlign = TextAlign.Center,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun GalleryAlbums(
    all: List<GalleryMedia>,
    albums: Map<String, List<GalleryMedia>>,
    current: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onDismiss)) {
        LazyColumn(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)).background(Color.White)) {
            itemsIndexed(listOf(null) + albums.keys) { index, id ->
                val items = if (id == null) all else albums.getValue(id)
                Row(
                    Modifier.fillMaxWidth().testTag("gallery_album_$index").selectable(id == current) { onSelect(id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GalleryThumbnail(items.first(), Modifier.size(56.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(55.dp)) {
                            Row(Modifier.weight(1f).padding(start = 16.dp)) {
                                Text(
                                    if (id == null) "最近项目" else items.first().bucketName,
                                    Modifier.weight(1f, fill = false),
                                    color = GalleryInk,
                                    fontSize = 17.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(" (${items.size})", color = Color(0xFF737373), fontSize = 17.sp, maxLines = 1)
                            }
                            if (id == current) Icon(Icons.Outlined.Check, null, Modifier.padding(horizontal = 16.dp), tint = GalleryGreen)
                        }
                        Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE5E5E5)))
                    }
                }
            }
        }
    }
}

@Composable
internal fun GalleryCheck(
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = index > 0
    Box(
        modifier.size(40.dp).toggleable(selected, role = Role.Checkbox) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .background(if (selected) GalleryGreen else Color.Black.copy(alpha = 0.15f), CircleShape)
                .border(1.2.dp, if (selected) GalleryGreen else Color.White.copy(alpha = 0.8f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Text(index.toString(), color = Color.White, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
internal fun GalleryActions(
    options: GalleryOptions,
    count: Int,
    original: Boolean,
    onOriginal: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onAction: (() -> Unit)?,
    preview: Boolean = false,
) {
    val enabled = preview || count > 0
    val foreground = if (preview) Color.White.copy(alpha = 0.8f) else GalleryInk
    Box(
        Modifier
            .fillMaxWidth()
            .background(if (preview) Color(0xFF202020) else Color(0xFFF7F7F7))
            .navigationBarsPadding()
            .heightIn(min = 56.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (!preview || onAction != null) {
            Text(
                if (preview) "编辑" else "预览",
                Modifier
                    .align(Alignment.CenterStart)
                    .testTag(if (preview) "gallery_edit" else "gallery_preview_selected")
                    .clickable(enabled = enabled) { onAction?.invoke() }
                    .padding(16.dp),
                color = if (enabled) foreground else Color(0xFF737373),
                fontSize = 17.sp,
            )
        }
        if (options.showOriginal) {
            Row(
                Modifier
                    .testTag("gallery_original")
                    .toggleable(original, role = Role.Checkbox, onValueChange = onOriginal)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(18.dp)
                        .border(1.2.dp, if (original) GalleryGreen else foreground.copy(alpha = 0.35f), CircleShape)
                        .background(if (original) GalleryGreen else Color.Transparent, CircleShape),
                ) {
                    if (original) Icon(Icons.Outlined.Check, null, Modifier.padding(2.dp), tint = Color.White)
                }
                Text("原图", Modifier.padding(start = 5.dp), color = foreground, fontSize = 17.sp)
            }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
                .testTag("gallery_confirm")
                .heightIn(min = 48.dp)
                .clickable(enabled = enabled, onClick = onConfirm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                options.confirmText + if (count > 0 && options.maxSelection > 1) "($count)" else "",
                Modifier
                    .widthIn(max = if (options.showOriginal) 120.dp else 168.dp)
                    .background(if (enabled) GalleryGreen else Color(0xFFE9E9E9), RoundedCornerShape(6.dp))
                    .heightIn(min = 32.dp)
                    .wrapContentHeight()
                    .padding(horizontal = 14.dp),
                color = if (enabled) Color.White.copy(alpha = 0.8f) else Color(0xFFB3B3B3),
                fontSize = 16.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
