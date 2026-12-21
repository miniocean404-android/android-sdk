package com.miniocean404.sdk.gallery.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.miniocean404.sdk.gallery.GalleryAccess
import com.miniocean404.sdk.gallery.GalleryCrop
import com.miniocean404.sdk.gallery.GalleryFilter
import com.miniocean404.sdk.gallery.GalleryMedia
import com.miniocean404.sdk.gallery.GalleryOptions
import com.miniocean404.sdk.gallery.GalleryResult
import com.miniocean404.sdk.gallery.GallerySelection
import com.miniocean404.sdk.gallery.editedGalleryMedia
import com.miniocean404.sdk.gallery.galleryAccess
import com.miniocean404.sdk.gallery.inspectGalleryMedia
import com.miniocean404.sdk.gallery.loadGallery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

internal val GalleryCrop.isChanged: Boolean
    get() = left > 0f || top > 0f || right < 1f || bottom < 1f

internal class GalleryPickerState(
    private val context: Context,
    val options: GalleryOptions,
) {
    var access by mutableStateOf(galleryAccess(context, options.allowVideos))
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var all by mutableStateOf<List<GalleryMedia>>(emptyList())
    var albums by mutableStateOf<Map<String, List<GalleryMedia>>>(emptyMap())
    var bucket by mutableStateOf<String?>(null)
    var filter by mutableStateOf(GalleryFilter.All)
    var columns by mutableIntStateOf(4)
    var fastScrolling by mutableStateOf(false)
    var original by mutableStateOf(false)
    var gridOrigin = Offset.Zero
    var preview by mutableStateOf<GalleryMedia?>(null)
    var editing by mutableStateOf<GalleryMedia?>(null)
    var busy by mutableStateOf(false)
    val selected = mutableStateListOf<Uri>()
    val inspected = mutableStateMapOf<Uri, GalleryMedia>()
    val edited = mutableStateMapOf<Uri, GalleryMedia>()
    val crops = mutableStateMapOf<Uri, GalleryCrop>()
    val positions = mutableMapOf<Uri, Long>()
    private var sources by mutableStateOf<Map<Uri, GalleryMedia>>(emptyMap())

    val selectedMedia: List<GalleryMedia>
        get() = selected.mapNotNull { inspected[it] ?: sources[it] }

    val actions: GalleryOptions
        get() =
            if (selected.any { it in edited || crops[it]?.isChanged == true }) {
                options.copy(confirmText = options.editedConfirmText)
            } else {
                options
            }

    suspend fun refresh() {
        loading = true
        error = null
        access = galleryAccess(context, options.allowVideos)
        val media =
            try {
                if (access == GalleryAccess.Denied) emptyList() else loadGallery(context, options.allowVideos)
            } catch (e: IOException) {
                error = "读取相册失败，${e.message}"
                emptyList()
            } catch (e: SecurityException) {
                error = "照片访问权限已更改，请重新授权"
                emptyList()
            }
        val (index, grouped) =
            withContext(Dispatchers.Default) {
                media.associateBy { it.uri } to media.groupBy { it.bucketId }
            }
        all = media
        albums = grouped
        selected.retainAll(index.keys)
        edited.keys.retainAll(index.keys)
        crops.keys.retainAll(index.keys)
        inspected.keys.toList().forEach { uri ->
            if (index[uri] != sources[uri]) inspected.remove(uri)
        }
        sources = index
        if (bucket !in grouped) bucket = null
        if (preview?.uri !in index || editing?.uri?.let { it !in index } == true) {
            preview = null
            editing = null
        }
        loading = false
    }

    suspend fun inspect(item: GalleryMedia): GalleryMedia? {
        inspected[item.uri]?.let { return it }
        val result =
            try {
                inspectGalleryMedia(context, item)
            } catch (e: IOException) {
                message = "无法读取媒体，请检查文件格式后重试"
                return null
            } catch (e: SecurityException) {
                message = "无法读取媒体，请重新授权"
                return null
            }
        if (sources[item.uri] != item) return null
        inspected[item.uri] = result
        return result
    }

    private fun accepts(
        item: GalleryMedia,
        result: GalleryMedia,
    ): Boolean {
        val others = selected.filterNot { it == item.uri }.mapNotNull { edited[it] ?: sources[it] }
        val problem = options.selectionError(others, result)
        if (problem != null) message = problem
        return problem == null
    }

    fun select(
        item: GalleryMedia,
        add: Boolean,
    ) {
        if (!add) {
            selected.remove(item.uri)
        } else if (item.uri !in selected && accepts(item, edited[item.uri] ?: item)) {
            if (options.maxSelection == 1) selected.clear()
            selected.add(item.uri)
        }
    }

    fun startEdit(item: GalleryMedia) {
        if (accepts(item, edited[item.uri] ?: item)) editing = inspected[item.uri] ?: item
    }

    suspend fun finishEdit(
        item: GalleryMedia,
        uri: Uri,
    ) {
        busy = true
        try {
            if (uri == item.uri) {
                edited.remove(item.uri)
                select(item, true)
                return
            }
            val result = editedGalleryMedia(context, item, uri)
            if (accepts(item, result)) {
                edited[item.uri] = result
                positions.remove(item.uri)
                crops.remove(item.uri)
                select(item, true)
            }
        } catch (e: IOException) {
            message = "读取编辑结果失败，${e.message}"
        } catch (e: SecurityException) {
            message = "无法访问编辑结果，请检查文件权限"
        } finally {
            busy = false
            editing = null
        }
    }

    suspend fun confirm(
        current: GalleryMedia?,
        onConfirm: (GalleryResult) -> Unit,
    ) {
        if (busy) return
        val candidates = if (current != null && (selected.isEmpty() || options.maxSelection == 1)) listOf(current) else selectedMedia
        if (candidates.isEmpty()) return
        busy = true
        try {
            val accepted = mutableListOf<GalleryMedia>()
            val items =
                candidates.map { source ->
                    val inspectedSource = inspect(source) ?: return
                    val item = edited[source.uri] ?: inspectedSource
                    options.selectionError(accepted, item)?.let {
                        message = it
                        return
                    }
                    accepted += item
                    GallerySelection(inspectedSource, edited[source.uri]?.uri, crops[source.uri])
                }
            onConfirm(GalleryResult(items, original))
        } finally {
            busy = false
        }
    }
}
