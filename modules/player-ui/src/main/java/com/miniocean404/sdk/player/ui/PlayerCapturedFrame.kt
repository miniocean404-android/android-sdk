package com.miniocean404.sdk.player.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateUtils
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.miniocean404.sdk.player.ui.state.VideoRect
import kotlin.math.roundToInt

internal sealed interface PlayerImageShare {
    class Film(
        val artwork: List<String>,
        val posterUrl: String?,
    ) : PlayerImageShare {
        var currentFrame by mutableStateOf<Bitmap?>(null)
    }

    class Screenshot(
        val capture: PlayerCapturedFrame,
    ) : PlayerImageShare
}

/** 快门时冻结视频、弹幕与影片资料。播放器继续走时，预览和导出仍共用这组数据。 */
internal class PlayerCapturedFrame(
    val pixels: Bitmap,
    val comments: Bitmap?,
    val title: String,
    val positionMs: Long,
) {
    fun render(
        includeComments: Boolean,
        includeInfo: Boolean,
    ): Bitmap {
        if (!includeInfo && (!includeComments || comments == null)) return pixels
        val margin = (pixels.height * .045f).roundToInt().coerceAtLeast(1)
        val infoWidth = if (includeInfo) (pixels.height * .55f).roundToInt().coerceAtLeast(3 * margin) else 0
        val out = Bitmap.createBitmap(pixels.width + infoWidth, pixels.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bounds = Rect(0, 0, pixels.width, pixels.height)
        canvas.drawBitmap(pixels, null, bounds, null)
        if (includeComments && comments != null) canvas.drawBitmap(comments, null, bounds, null)
        if (includeInfo) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRect(pixels.width.toFloat(), 0f, out.width.toFloat(), out.height.toFloat(), paint)
            canvas.translate((pixels.width + margin).toFloat(), margin.toFloat())
            paint.color = Color.BLACK
            paint.textSize = pixels.height * .062f
            paint.isFakeBoldText = true
            StaticLayout.Builder
                .obtain(title, 0, title.length, paint, infoWidth - margin * 2)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(5)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
                .draw(canvas)
            paint.textSize = pixels.height * .048f
            paint.isFakeBoldText = false
            canvas.drawText(DateUtils.formatElapsedTime(positionMs / 1000), 0f, pixels.height - 2f * margin, paint)
        }
        return out
    }
}

/** 弹幕以播放器坐标绘制，先裁掉视频外的黑边，再映射到解码帧。 */
internal fun captureComments(
    view: View,
    video: VideoRect,
): Bitmap? {
    if (!view.isShown || view.width <= 0 || view.height <= 0 || video.empty) return null
    val layer = Bitmap.createBitmap(video.width, video.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(layer)
    canvas.translate(-video.left.toFloat(), -video.top.toFloat())
    view.draw(canvas)
    return layer
}
