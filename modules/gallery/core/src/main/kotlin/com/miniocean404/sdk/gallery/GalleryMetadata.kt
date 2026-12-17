package com.miniocean404.sdk.gallery

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.nio.channels.Channels
import java.nio.channels.FileChannel

private inline fun <T> Context.readGalleryFile(
    uri: Uri,
    block: (FileChannel) -> T,
): T {
    val descriptor = contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("无法打开媒体，请重新选择")
    return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { block(it.channel) }
}

/** 仅在缩略图可见、预览或筛选实况图时读取文件内容。 */
public suspend fun inspectGalleryMedia(
    context: Context,
    media: GalleryMedia,
): GalleryMedia =
    withContext(Dispatchers.IO) {
        if (media.isVideo) return@withContext context.readVideo(media)
        val photo = context.readGalleryFile(media.uri) { it.inspectPhoto() }
        val companion =
            media.companionVideo?.takeIf { uri ->
                photo.clip == null && context.readGalleryFile(uri) { it.isCompanion(photo) }
            }
        media.copy(isLive = photo.clip != null || companion != null, isHdr = photo.hdr, companionVideo = companion)
    }

private fun Context.readVideo(media: GalleryMedia): GalleryMedia {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(this, media.uri, null)
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            if (format.getString(MediaFormat.KEY_MIME)?.startsWith("video/") != true) continue
            val transfer = format.optionalInt(MediaFormat.KEY_COLOR_TRANSFER)
            val rotation = format.optionalInt(MediaFormat.KEY_ROTATION)
            val swap = rotation == 90 || rotation == 270
            val width = format.optionalInt(MediaFormat.KEY_WIDTH)
            val height = format.optionalInt(MediaFormat.KEY_HEIGHT)
            val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000 else null
            return media.copy(
                width = (if (swap) height else width) ?: media.width,
                height = (if (swap) width else height) ?: media.height,
                durationMillis = duration ?: media.durationMillis,
                isHdr = transfer == MediaFormat.COLOR_TRANSFER_HLG || transfer == MediaFormat.COLOR_TRANSFER_ST2084,
            )
        }
        throw IOException("未找到可读取的视频轨道，请检查视频格式")
    } catch (e: IllegalArgumentException) {
        throw IOException("视频元数据无效，请检查视频格式", e)
    } finally {
        extractor.release()
    }
}

private fun MediaFormat.optionalInt(key: String): Int? = if (containsKey(key)) getInteger(key) else null

/** 编辑器导出的照片已校正方向，视频截帧可能改变媒体类型。 */
public suspend fun editedGalleryMedia(
    context: Context,
    original: GalleryMedia,
    editedUri: Uri,
): GalleryMedia =
    withContext(Dispatchers.IO) {
        if (editedUri == original.uri) return@withContext inspectGalleryMedia(context, original)
        val mime = context.contentResolver.getType(editedUri)
        val video =
            when {
                mime?.startsWith("image/") == true -> false
                mime?.startsWith("video/") == true -> true
                else -> throw IOException("无法识别编辑结果，请重新导出")
            }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val size =
            context.readGalleryFile(editedUri) { channel ->
                if (!video) {
                    BitmapFactory.decodeStream(Channels.newInputStream(channel), null, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("无法读取图片尺寸，请重新导出")
                }
                channel.size()
            }
        val edited =
            original.copy(
                uri = editedUri,
                displayName = editedUri.lastPathSegment ?: original.displayName,
                width = bounds.outWidth,
                height = bounds.outHeight,
                sizeBytes = size,
                durationMillis = 0,
                isVideo = video,
                isLive = false,
                companionVideo = null,
            )
        inspectGalleryMedia(context, edited)
    }

/** 播放结束后关闭，自动删除从单文件实况图提取的视频副本。 */
public class GalleryLiveVideo internal constructor(
    public val uri: Uri,
    private val temporaryFile: File? = null,
) : Closeable {
    override fun close() {
        if (temporaryFile != null && temporaryFile.exists() && !temporaryFile.delete()) {
            Log.w("GalleryLiveVideo", "cleanup_failed=true")
        }
    }
}

public suspend fun openLiveVideo(
    context: Context,
    media: GalleryMedia,
): GalleryLiveVideo? {
    if (media.isVideo) return null
    var pending: GalleryLiveVideo? = null
    try {
        return withContext(Dispatchers.IO) {
            context.readGalleryFile(media.uri) { source ->
                val photo = source.inspectPhoto()
                val clip = photo.clip
                if (clip == null) {
                    val uri = media.companionVideo ?: return@readGalleryFile null
                    return@readGalleryFile if (context.readGalleryFile(uri) { it.isCompanion(photo) }) GalleryLiveVideo(uri) else null
                }
                val file = File.createTempFile("gallery-live-", ".mp4", context.cacheDir)
                val result = GalleryLiveVideo(Uri.fromFile(file), file)
                pending = result
                file.outputStream().use { output ->
                    var copied = 0L
                    while (copied < clip.length) {
                        ensureActive()
                        val count = source.transferTo(clip.offset + copied, minOf(clip.length - copied, 1024 * 1024L), output.channel)
                        if (count == 0L) throw IOException("提取实况视频时文件已变化，请刷新相册")
                        copied += count
                    }
                }
                result
            }
        }.also { pending = null }
    } finally {
        pending?.close()
    }
}
