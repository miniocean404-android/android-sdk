package com.miniocean404.sdk.gallery.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.miniocean404.sdk.gallery.GalleryMedia
import kotlin.math.abs

@Composable
internal fun PreviewSelection(
    selected: List<GalleryMedia>,
    current: Uri,
    edited: Map<Uri, GalleryMedia>,
    onSelect: (GalleryMedia) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val move by rememberUpdatedState(onMove)
    var dragged by remember { mutableStateOf<Uri?>(null) }
    var center by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(current, selected.size) {
        val index = selected.indexOfFirst { it.uri == current }
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            listState.animateScrollToItem(index)
        }
    }
    LaunchedEffect(dragged) {
        val key = dragged ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val layout = listState.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.key == key }
            if (item == null) {
                dragged = null
                break
            }
            val edge = item.size / 2
            val speed =
                when {
                    center < layout.viewportStartOffset + edge -> -item.size / 10f
                    center > layout.viewportEndOffset - edge -> item.size / 10f
                    else -> 0f
                }
            val target = layout.visibleItemsInfo.minByOrNull { abs(center - it.offset - it.size / 2f) }
            if (target != null && target.index != item.index) move(item.index, target.index)
            if (speed != 0f) listState.scrollBy(speed)
        }
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().background(Color(0xE6202020)).testTag("gallery_selected"),
        state = listState,
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(selected, key = { _, media -> media.uri }) { index, media ->
            val uri = media.uri
            Box(
                Modifier
                    .size(60.dp)
                    .testTag("gallery_selected_$index")
                    .zIndex(if (uri == dragged) 1f else 0f)
                    .graphicsLayer {
                        if (uri == dragged) {
                            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == uri }
                            if (info != null) translationX = center - info.offset - info.size / 2f
                        }
                    }.pointerInput(uri) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == uri }?.let {
                                    center = it.offset + it.size / 2f
                                    dragged = uri
                                }
                            },
                            onDragCancel = { dragged = null },
                            onDragEnd = { dragged = null },
                        ) { change, offset ->
                            change.consume()
                            center = (center + offset.x).coerceIn(0f, listState.layoutInfo.viewportEndOffset.toFloat() - 1f)
                        }
                    }.clickable { onSelect(media) }
                    .then(if (current == uri) Modifier.border(2.dp, GalleryGreen) else Modifier),
            ) {
                GalleryThumbnail(edited[uri] ?: media, Modifier.fillMaxSize())
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(18.dp)
                        .background(GalleryGreen, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text((index + 1).toString(), color = Color.White, fontSize = 11.sp)
                }
            }
        }
    }
}
