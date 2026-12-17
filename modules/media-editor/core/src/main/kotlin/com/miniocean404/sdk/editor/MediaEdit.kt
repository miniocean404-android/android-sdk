package com.miniocean404.sdk.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

public class EditProvider : FileProvider()

/** Normalized coordinates relative to the upright source, before applying the user rotation. */
public data class CropRect(
    public val left: Float = 0f,
    public val top: Float = 0f,
    public val right: Float = 1f,
    public val bottom: Float = 1f,
) {
    init {
        require(left >= 0 && top >= 0 && right <= 1 && bottom <= 1 && left < right && top < bottom) {
            "裁剪区域必须位于原图内且宽高不能为零"
        }
    }
}

/** The transparent annotation layer covers the entire upright source. Rotation is clockwise. */
public data class MediaEdit(
    public val crop: CropRect = CropRect(),
    public val rotation: Int = 0,
    public val overlay: Bitmap? = null,
    public val startMs: Long = 0,
    public val endMs: Long? = null,
    public val music: Uri? = null,
    public val musicStartMs: Long = 0,
    public val musicEndMs: Long? = null,
    public val originalVolume: Float = 1f,
    public val musicVolume: Float = 1f,
    public val frameMs: Long? = null,
    public val flattenPhoto: Boolean = false,
    public val copyVideo: Boolean = false,
) {
    init {
        require(rotation % 90 == 0) { "仅支持直角旋转" }
        require(validRange(startMs, endMs)) { "请检查视频起止时间" }
        require(validRange(musicStartMs, musicEndMs)) { "请检查配乐起止时间" }
        require(originalVolume in 0f..1f && musicVolume in 0f..1f) { "音量必须在 0 到 1 之间" }
        require(frameMs == null || frameMs in 0..Long.MAX_VALUE / 1000) { "请检查封面时间" }
        require(overlay?.isRecycled != true) { "标注图层已释放，请重新生成" }
    }

    internal val hasVisualEdits: Boolean
        get() = rotation % 360 != 0 || crop != CropRect() || overlay != null

    internal val hasVideoEdits: Boolean
        get() = startMs != 0L || endMs != null || (music != null && musicVolume > 0f) || originalVolume != 1f
}

private fun validRange(
    start: Long,
    end: Long?,
): Boolean = start in 0 until Long.MAX_VALUE / 1000 && (end == null || (end > start && end <= Long.MAX_VALUE / 1000))

/** Unedited inputs keep their URI. Edited results are temporary content URIs. Progress runs on Main. */
public suspend fun exportMedia(
    context: Context,
    source: Uri,
    video: Boolean,
    edit: MediaEdit,
    onProgress: (Float) -> Unit = {},
): Uri {
    require(video || (edit.frameMs == null && !edit.hasVideoEdits && !edit.copyVideo)) { "仅视频支持时间轴、配乐和截帧" }
    val movie = video && edit.frameMs == null
    require(!movie || !edit.flattenPhoto) { "请先选择要导出的帧" }
    if (!edit.hasVisualEdits && !edit.hasVideoEdits && edit.frameMs == null && !edit.flattenPhoto && !edit.copyVideo) {
        withContext(Dispatchers.Main.immediate) { onProgress(1f) }
        return source
    }
    return exportResult(context, if (movie) ".mp4" else ".jpg", onProgress) { file ->
        if (movie) {
            exportVideo(context, source, edit, file, onProgress)
        } else {
            exportPhoto(context, source, edit, file, onProgress)
        }
    }
}

internal suspend fun exportResult(
    context: Context,
    extension: String,
    onProgress: (Float) -> Unit,
    write: suspend (File) -> Unit,
): Uri =
    withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "sdk-editor")
        if (!dir.mkdirs() && !dir.isDirectory) throw IOException("无法创建编辑缓存目录，请检查剩余空间")
        val file = File(dir, UUID.randomUUID().toString() + extension)
        var success = false
        try {
            withContext(Dispatchers.Main.immediate) { onProgress(0f) }
            write(file)
            ensureActive()
            val uri = FileProvider.getUriForFile(context, context.packageName + ".sdk.editor", file)
            withContext(Dispatchers.Main.immediate) { onProgress(1f) }
            success = true
            uri
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            throw IOException("无权读取素材，请重新授权", e)
        } catch (e: IllegalStateException) {
            throw IOException("导出失败，请检查媒体格式或编解码能力", e)
        } finally {
            if (!success) file.discard()
        }
    }

internal fun File.discard() {
    if (exists() && !delete()) android.util.Log.w("MediaEdit", "cleanup_failed=true")
}
