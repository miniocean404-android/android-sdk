package com.miniocean404.sdk.gallery.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import com.miniocean404.sdk.gallery.GalleryFilter
import com.miniocean404.sdk.gallery.GalleryLiveVideo
import com.miniocean404.sdk.gallery.GalleryMedia
import com.miniocean404.sdk.gallery.GalleryResult
import com.miniocean404.sdk.gallery.openLiveVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

@Composable
internal fun GalleryDetail(
    state: GalleryPickerState,
    initial: GalleryMedia,
    items: List<GalleryMedia>,
    grid: LazyGridState,
    onConfirm: (GalleryResult) -> Unit,
    onRecognize: ((Uri) -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val selected = state.selected
    GalleryPreview(
        initial = initial,
        items = items,
        selected = state.selectedMedia,
        options = if (state.options.maxSelection == 1) state.options else state.actions,
        cover = state.filter == GalleryFilter.Fullscreen,
        original = state.original,
        onOriginal = { state.original = it },
        onToggle = { state.select(it, it.uri !in selected) },
        onMove = { from, to -> selected.add(to, selected.removeAt(from)) },
        onConfirm = { scope.launch { state.confirm(it, onConfirm) } },
        onEdit = state::startEdit,
        onRecognize = onRecognize?.let { recognize -> { media -> recognize(state.edited[media.uri]?.uri ?: media.uri) } },
        onCrop = { media, crop -> state.crops[media.uri] = crop },
        thumbnailBounds = { media ->
            grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == media.uri }?.let {
                Rect(state.gridOrigin + it.offset.toOffset(), it.size.toSize())
            }
        },
        onCurrent = { media ->
            scope.launch { state.inspect(media) }
            if (grid.layoutInfo.visibleItemsInfo.none { it.key == media.uri }) {
                var index = items.indexOfFirst { it.uri == media.uri }
                if (index < 0) {
                    state.bucket = null
                    state.filter = GalleryFilter.All
                    index = state.all.indexOfFirst { it.uri == media.uri }
                }
                if (index >= 0) grid.requestScrollToItem(index)
            }
        },
        onDismiss = { state.preview = null },
        positions = state.positions,
        edited = state.edited,
        inspected = state.inspected,
        crops = state.crops,
        editing = state.editing != null,
    )
}

@Composable
internal fun GalleryEdit(
    state: GalleryPickerState,
    item: GalleryMedia,
    editor: @Composable (GalleryMedia, () -> Unit, (Uri) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember(item) { mutableStateOf<GalleryMedia?>(null) }
    LaunchedEffect(item) {
        val media = state.edited[item.uri] ?: state.inspect(item)
        if (media == null) {
            state.editing = null
            return@LaunchedEffect
        }
        if (!media.isLive) {
            source = media
            return@LaunchedEffect
        }
        var live: GalleryLiveVideo? = null
        try {
            live = openLiveVideo(context, media) ?: throw IOException("找不到实况视频，请刷新相册")
            source = media.copy(companionVideo = live.uri)
            awaitCancellation()
        } catch (e: IOException) {
            state.message = "无法打开实况视频，${e.message}"
            state.editing = null
        } catch (e: SecurityException) {
            state.message = "实况视频权限已失效，请重新授权"
            state.editing = null
        } finally {
            withContext(Dispatchers.IO + NonCancellable) { live?.close() }
        }
    }
    BackHandler { state.editing = null }
    Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
        val media = source
        if (media == null) {
            Box(Modifier.fillMaxSize().clickable { }, Alignment.Center) {
                CircularProgressIndicator(color = GalleryGreen)
            }
        } else {
            editor(media, { state.editing = null }) { uri -> scope.launch { state.finishEdit(item, uri) } }
        }
    }
}
