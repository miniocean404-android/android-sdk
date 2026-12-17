package com.miniocean404.sdk.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

internal suspend fun exportPhoto(
    context: Context,
    source: Uri,
    edit: MediaEdit,
    file: File,
    onProgress: (Float) -> Unit,
    motion: Boolean = false,
) {
    val image =
        if (edit.frameMs != null) {
            extractFrame(context, source, edit.frameMs)
        } else {
            decode(context, source, edit.overlay != null)
        }
    try {
        withContext(Dispatchers.Main.immediate) { onProgress(.35f) }
        val rendered = render(image, edit)
        try {
            withContext(Dispatchers.Main.immediate) { onProgress(.7f) }
            // A Motion Photo directory here contains exactly two items, without a third gain-map JPEG.
            if (motion && Build.VERSION.SDK_INT >= 34) rendered.gainmap = null
            file.outputStream().buffered().use { stream ->
                if (!rendered.compress(Bitmap.CompressFormat.JPEG, 96, stream)) {
                    throw IOException("无法写入 JPEG，请检查可用空间")
                }
            }
        } finally {
            if (rendered !== image) rendered.recycle()
        }
    } finally {
        image.recycle()
    }
}

private fun extractFrame(
    context: Context,
    uri: Uri,
    frameMs: Long,
): Bitmap {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        return retriever.getFrameAtTime(frameMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: throw IOException("无法提取封面，请选择其他时间点")
    } catch (e: IllegalArgumentException) {
        throw IOException("无法打开视频，请检查视频格式及访问权限", e)
    } finally {
        retriever.release()
    }
}

private fun decode(
    context: Context,
    uri: Uri,
    mutable: Boolean,
): Bitmap {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 28) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = mutable
        }
    }

    fun open() = resolver.openInputStream(uri) ?: throw IOException("无法读取图片，请重新选择文件")
    val exif = open().use { ExifInterface(it) }
    val options = BitmapFactory.Options().apply { inMutable = mutable }
    val bitmap = open().use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("无法解码图片，请检查图片格式")
    if (!exif.isFlipped && exif.rotationDegrees == 0) return bitmap
    val matrix =
        Matrix().apply {
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
        if (it !== bitmap) bitmap.recycle()
    }
}

internal fun render(
    image: Bitmap,
    edit: MediaEdit,
): Bitmap {
    val base =
        if (edit.overlay != null && !image.isMutable) {
            image.copy(Bitmap.Config.ARGB_8888, true) ?: throw IOException("无法创建标注图层，请检查可用内存")
        } else {
            image
        }
    edit.overlay?.let {
        Canvas(base).drawBitmap(it, null, Rect(0, 0, base.width, base.height), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    if (edit.crop == CropRect() && edit.rotation % 360 == 0) return base
    val left = (edit.crop.left * base.width).roundToInt().coerceAtMost(base.width - 1)
    val top = (edit.crop.top * base.height).roundToInt().coerceAtMost(base.height - 1)
    val width = (edit.crop.right * base.width).roundToInt().coerceAtLeast(left + 1) - left
    val height = (edit.crop.bottom * base.height).roundToInt().coerceAtLeast(top + 1) - top
    val matrix = Matrix().apply { setRotate((edit.rotation % 360).toFloat()) }
    return Bitmap.createBitmap(base, left, top, width, height, matrix, true).also {
        if (base !== image && base !== it) base.recycle()
    }
}
