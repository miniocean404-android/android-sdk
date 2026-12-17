package com.miniocean404.sdk.gallery

import android.net.Uri

public data class GalleryMedia(
    public val uri: Uri,
    public val displayName: String,
    public val width: Int,
    public val height: Int,
    public val durationMillis: Long,
    public val sizeBytes: Long,
    public val bucketId: String,
    public val bucketName: String,
    public val isVideo: Boolean,
    public val isLive: Boolean = false,
    public val isHdr: Boolean = false,
    public val companionVideo: Uri? = null,
    public val dateAddedSeconds: Long = 0,
) {
    public val isFullscreen: Boolean
        get() = !isVideo && fullscreenSize(width, height)
}

internal fun fullscreenSize(
    width: Int,
    height: Int,
): Boolean = height > width && width > 1440 && height > 2560

public enum class GalleryFilter {
    All,
    Photos,
    Videos,
    Live,
    Fullscreen,
    ;

    public fun matches(media: GalleryMedia): Boolean =
        when (this) {
            All -> true
            Photos -> !media.isVideo
            Videos -> media.isVideo
            Live -> !media.isVideo && media.isLive
            Fullscreen -> media.isFullscreen
        }
}

public data class GalleryOptions(
    public val maxSelection: Int = 9,
    public val allowVideos: Boolean = true,
    public val allowMixed: Boolean = true,
    public val allowEditing: Boolean = true,
    public val showOriginal: Boolean = true,
    public val maxDurationMillis: Long = Long.MAX_VALUE,
    public val maxSizeBytes: Long = Long.MAX_VALUE,
    public val confirmText: String = "发送",
    public val editedConfirmText: String = confirmText,
) {
    init {
        require(maxSelection > 0 && maxDurationMillis > 0 && maxSizeBytes > 0)
        require(confirmText.isNotBlank() && editedConfirmText.isNotBlank())
    }

    public fun selectionError(
        selected: List<GalleryMedia>,
        media: GalleryMedia,
    ): String? =
        when {
            media.isVideo && !allowVideos -> "请选择照片"
            maxSizeBytes != Long.MAX_VALUE && media.sizeBytes <= 0 -> "无法获取文件大小"
            media.sizeBytes > maxSizeBytes -> "文件超过大小限制"
            media.isVideo && maxDurationMillis != Long.MAX_VALUE && media.durationMillis <= 0 -> "无法获取视频时长"
            media.isVideo && media.durationMillis > maxDurationMillis -> "视频超过时长限制"
            selected.any { it.uri == media.uri } -> null
            maxSelection == 1 -> null
            selected.size >= maxSelection -> "最多选择 $maxSelection 项"
            !allowMixed && selected.any { it.isVideo != media.isVideo } -> "照片和视频不能混选"
            else -> null
        }
}

/** 已校正方向的原图坐标，以宽高的比例表示，左上角为 (0, 0)。 */
public data class GalleryCrop(
    public val left: Float,
    public val top: Float,
    public val right: Float,
    public val bottom: Float,
) {
    init {
        require(left >= 0f && left < right && right <= 1f)
        require(top >= 0f && top < bottom && bottom <= 1f)
    }
}

public data class GallerySelection(
    public val media: GalleryMedia,
    public val editedUri: Uri? = null,
    public val crop: GalleryCrop? = null,
)

public data class GalleryResult(
    public val items: List<GallerySelection>,
    public val original: Boolean,
)
