package com.miniocean404.sdk.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.VideoFrameDecoder
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.miniocean404.sdk.gallery.GalleryMedia

@Composable
internal fun GalleryThumbnail(
    media: GalleryMedia,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uri = media.uri
    val request =
        remember(context, uri, media.isVideo) {
            ImageRequest
                .Builder(context)
                .data(uri)
                .apply { if (media.isVideo) decoderFactory(VideoFrameDecoder.Factory()) }
                .build()
        }
    AsyncImage(request, media.displayName, modifier.background(Color(0xFFEAEAEA)), contentScale = ContentScale.Crop)
}

@Composable
private fun GalleryTile(media: GalleryMedia) {
    val label =
        buildList {
            if (media.isVideo) {
                val seconds = media.durationMillis / 1000
                add("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}")
            }
            if (media.isHdr) add("HDR")
            if (media.isLive) add("LIVE")
        }.joinToString(" ")
    if (label.isEmpty()) {
        GalleryThumbnail(media, Modifier.fillMaxSize())
    } else {
        val backdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize()) {
            GalleryThumbnail(media, Modifier.fillMaxSize().layerBackdrop(backdrop))
            Text(
                label,
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .drawPlainBackdrop(backdrop, shape = { CircleShape }, effects = { blur(5.dp.toPx()) })
                    .background(Color.Black.copy(alpha = 0.42f), CircleShape)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun GalleryGrid(
    state: GalleryPickerState,
    items: List<GalleryMedia>,
    grid: LazyGridState,
    onOpen: (GalleryMedia) -> Unit,
) {
    val latest by rememberUpdatedState(items)
    LazyVerticalGrid(
        GridCells.Fixed(state.columns),
        Modifier
            .fillMaxSize()
            .padding(horizontal = 2.dp)
            .testTag("gallery_grid")
            .onGloballyPositioned { state.gridOrigin = it.positionInRoot() }
            .pointerInput(state, grid) {
                galleryGestures(
                    grid,
                    multi = state.options.maxSelection > 1,
                    columns = { state.columns },
                    setColumns = { state.columns = it },
                    isSelected = { latest.getOrNull(it)?.uri in state.selected },
                    select = { index, adding -> latest.getOrNull(index)?.let { state.select(it, adding) } },
                )
            },
        state = grid,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(items, key = { _, item -> item.uri }) { index, item ->
            val type = if (item.isVideo) "Video" else "Image"
            val checked = state.selected.indexOf(item.uri) + 1
            // 快速定位时优先加载缩略图，松手后只检查停留位置的 HDR 和实况信息。
            if (!state.fastScrolling) LaunchedEffect(item) { state.inspect(item) }
            Box(
                Modifier
                    .aspectRatio(1f)
                    .clipToBounds()
                    .testTag("gallery_media_${type}_${item.uri.lastPathSegment}")
                    .clickable(role = Role.Button) { onOpen(item) },
            ) {
                Box(Modifier.fillMaxSize().testTag("gallery_media_$index")) {
                    GalleryTile(state.edited[item.uri] ?: state.inspected[item.uri] ?: item)
                    if (checked > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f)))
                }
                GalleryCheck(
                    checked,
                    { state.select(item, checked == 0) },
                    Modifier
                        .align(Alignment.TopEnd)
                        .testTag("gallery_check_$index")
                        .semantics { contentDescription = "选择${item.displayName}" },
                )
            }
        }
    }
}
