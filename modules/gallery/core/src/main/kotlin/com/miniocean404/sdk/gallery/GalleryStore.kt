package com.miniocean404.sdk.gallery

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore.Images.Media
import android.provider.MediaStore.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

public enum class GalleryAccess {
    Full,
    Partial,
    Denied,
}

public fun galleryPermissions(allowVideos: Boolean): Array<String> =
    if (Build.VERSION.SDK_INT < 33) {
        arrayOf(READ_EXTERNAL_STORAGE)
    } else {
        buildList {
            add(READ_MEDIA_IMAGES)
            if (allowVideos) add(READ_MEDIA_VIDEO)
            if (Build.VERSION.SDK_INT >= 34) add(READ_MEDIA_VISUAL_USER_SELECTED)
        }.toTypedArray()
    }

private fun Context.granted(permission: String): Boolean = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

public fun galleryAccess(
    context: Context,
    allowVideos: Boolean,
): GalleryAccess {
    val permissions = galleryPermissions(allowVideos)
    return when {
        permissions.filterNot { it == READ_MEDIA_VISUAL_USER_SELECTED }.all(context::granted) -> GalleryAccess.Full
        permissions.any(context::granted) -> GalleryAccess.Partial
        else -> GalleryAccess.Denied
    }
}

public suspend fun latestPhoto(context: Context): GalleryMedia? =
    withContext(Dispatchers.IO) {
        if (galleryAccess(context, false) == GalleryAccess.Denied) null else context.queryMedia(false, true).firstOrNull()
    }

public suspend fun loadGallery(
    context: Context,
    allowVideos: Boolean = true,
): List<GalleryMedia> =
    withContext(Dispatchers.IO) {
        if (galleryAccess(context, allowVideos) == GalleryAccess.Denied) return@withContext emptyList()
        val partial = Build.VERSION.SDK_INT >= 34 && context.granted(READ_MEDIA_VISUAL_USER_SELECTED)
        val items = mutableListOf<GalleryMedia>()
        if (partial || Build.VERSION.SDK_INT < 33 || context.granted(READ_MEDIA_IMAGES)) {
            items.addAll(context.queryMedia(false))
        }
        if (allowVideos && (partial || Build.VERSION.SDK_INT < 33 || context.granted(READ_MEDIA_VIDEO))) {
            items.addAll(context.queryMedia(true))
        }
        val companions =
            items
                .filter { it.isVideo && (it.displayName.endsWith(".mov", true) || it.displayName.endsWith(".mp4", true)) }
                .groupBy { it.pairKey() }
        items.sortedByDescending { it.dateAddedSeconds }.map { media ->
            val companion = if (!media.isVideo) companions[media.pairKey()]?.singleOrNull() else null
            if (companion == null) media else media.copy(companionVideo = companion.uri)
        }
    }

private fun GalleryMedia.pairKey(): Pair<String, String> = bucketId to displayName.substringBeforeLast('.').lowercase()

private suspend fun Context.queryMedia(
    video: Boolean,
    firstOnly: Boolean = false,
): List<GalleryMedia> {
    val collection = if (video) Video.Media.EXTERNAL_CONTENT_URI else Media.EXTERNAL_CONTENT_URI
    val projection =
        arrayOf(
            Media._ID,
            Media.DISPLAY_NAME,
            Media.WIDTH,
            Media.HEIGHT,
            Media.SIZE,
            Media.BUCKET_ID,
            Media.BUCKET_DISPLAY_NAME,
            Media.DATE_ADDED,
            if (video) Video.Media.DURATION else Media.ORIENTATION,
        )
    val order = "${Media.DATE_ADDED} DESC, ${Media._ID} DESC"
    val items = mutableListOf<GalleryMedia>()
    val selection =
        buildList {
            add("${Media.SIZE} > 0")
            if (Build.VERSION.SDK_INT >= 29) add("${Media.IS_PENDING} = 0")
            if (Build.VERSION.SDK_INT >= 30) add("${Media.IS_TRASHED} = 0")
        }.joinToString(" AND ")
    val cursor = contentResolver.query(collection, projection, selection, null, order) ?: throw IOException("系统未返回相册数据")
    cursor.use {
        while (it.moveToNext()) {
            currentCoroutineContext().ensureActive()
            val swap = !video && it.getInt(8) in listOf(90, 270)
            val bucket = it.getString(5).orEmpty()
            val album = it.getString(6) ?: "其他"
            items +=
                GalleryMedia(
                    uri = ContentUris.withAppendedId(collection, it.getLong(0)),
                    displayName = it.getString(1).orEmpty(),
                    width = it.getInt(if (swap) 3 else 2),
                    height = it.getInt(if (swap) 2 else 3),
                    durationMillis = if (video) it.getLong(8) else 0L,
                    sizeBytes = it.getLong(4),
                    bucketId = bucket.ifEmpty { album },
                    bucketName = album,
                    dateAddedSeconds = it.getLong(7),
                    isVideo = video,
                )
            if (firstOnly) break
        }
    }
    return items
}
