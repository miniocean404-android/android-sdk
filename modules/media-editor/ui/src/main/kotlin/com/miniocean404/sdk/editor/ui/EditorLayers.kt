package com.miniocean404.sdk.editor.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import com.miniocean404.sdk.editor.CropRect
import kotlin.math.min

internal enum class Tool {
    PEN,
    ERASE,
    STICKER,
    TEXT,
    CROP,
    MOSAIC,
    TRIM,
    MUSIC,
    COVER,
}

internal data class Mark(
    val tool: Tool,
    val points: List<Offset>,
    val color: Color,
    val text: String = "",
)

internal data class Layers(
    val marks: List<Mark> = emptyList(),
    val crop: CropRect = CropRect(),
    val rotation: Int = 0,
)

private fun Canvas.drawMark(
    mark: Mark,
    mosaic: Bitmap?,
    width: Int = this.width,
    height: Int = this.height,
) {
    val scale = min(width, height).toFloat()
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mark.color.toArgb()
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = scale * if (mark.tool == Tool.PEN) .009f else .065f
        }
    val start = mark.points.first()
    if (mark.text.isNotEmpty()) {
        paint.textSize = scale * if (mark.tool == Tool.STICKER) .16f else .08f
        paint.textAlign = Paint.Align.CENTER
        paint.setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
        drawText(mark.text, start.x * width, start.y * height - (paint.descent() + paint.ascent()) / 2, paint)
        return
    }
    val path = Path()
    path.moveTo(start.x * width, start.y * height)
    for (point in mark.points) path.lineTo(point.x * width, point.y * height)
    paint.style = Paint.Style.STROKE
    when (mark.tool) {
        Tool.MOSAIC -> {
            if (mosaic != null) {
                val mask = Path()
                paint.getFillPath(path, mask)
                save()
                clipPath(mask)
                drawBitmap(mosaic, null, Rect(0, 0, width, height), Paint().apply { isFilterBitmap = false })
                restore()
            }
        }

        Tool.ERASE -> {
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            drawPath(path, paint)
        }

        else -> {
            drawPath(path, paint)
        }
    }
}

internal fun Layers.overlay(
    width: Int,
    height: Int,
    mosaic: Bitmap?,
): Bitmap? {
    if (marks.isEmpty()) return null
    val scale = min(1f, 2560f / maxOf(width, height))
    val bitmap =
        Bitmap.createBitmap(
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
    val canvas = Canvas(bitmap)
    marks.forEach { canvas.drawMark(it, mosaic) }
    return bitmap
}

internal fun CropRect.resize(
    at: Offset,
    delta: Offset,
): CropRect {
    val leftSide = at.x < (left + right) / 2
    val topSide = at.y < (top + bottom) / 2
    return CropRect(
        if (leftSide) (left + delta.x).coerceIn(0f, right - .08f) else left,
        if (topSide) (top + delta.y).coerceIn(0f, bottom - .08f) else top,
        if (leftSide) right else (right + delta.x).coerceIn(left + .08f, 1f),
        if (topSide) bottom else (bottom + delta.y).coerceIn(top + .08f, 1f),
    )
}

@Composable
internal fun LayerCanvas(
    layers: Layers,
    tool: Tool?,
    color: Color,
    mosaic: Bitmap?,
    modifier: Modifier,
    commit: (Layers) -> Unit,
) {
    var draft by remember(layers, tool) { mutableStateOf(layers) }
    Canvas(
        modifier
            .testTag("editor_canvas")
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(layers, tool, color) {
                var start = Offset.Zero
                var movable = -1

                fun normalized(offset: Offset) = Offset(offset.x / size.width, offset.y / size.height)
                detectDragGestures(
                    onDragStart = { at ->
                        start = normalized(at)
                        movable =
                            layers.marks.indexOfLast {
                                it.text.isNotEmpty() && (it.points.first() - start).getDistance() < .13f
                            }
                        if (tool == Tool.PEN || tool == Tool.ERASE || tool == Tool.MOSAIC) {
                            draft = layers.copy(marks = layers.marks + Mark(tool, listOf(start), color))
                        }
                    },
                    onDragEnd = { if (draft != layers) commit(draft) },
                    onDragCancel = { draft = layers },
                ) { change, _ ->
                    val point = normalized(change.position)
                    when (tool) {
                        Tool.CROP -> {
                            draft = layers.copy(crop = layers.crop.resize(start, point - start))
                        }

                        Tool.PEN, Tool.ERASE, Tool.MOSAIC -> {
                            val mark = draft.marks.last()
                            draft = draft.copy(marks = draft.marks.dropLast(1) + mark.copy(points = mark.points + point))
                        }

                        else -> {
                            if (movable >= 0) {
                                val mark = layers.marks[movable]
                                val moved = mark.points.first() + point - start
                                val position = Offset(moved.x.coerceIn(0f, 1f), moved.y.coerceIn(0f, 1f))
                                draft =
                                    layers.copy(
                                        marks =
                                            layers.marks.toMutableList().apply {
                                                this[movable] = mark.copy(points = listOf(position))
                                            },
                                    )
                            }
                        }
                    }
                }
            },
    ) {
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            draft.marks.forEach { native.drawMark(it, mosaic, size.width.toInt(), size.height.toInt()) }
        }
        if (tool == Tool.CROP) {
            val crop = draft.crop
            val left = crop.left * size.width
            val top = crop.top * size.height
            val w = (crop.right - crop.left) * size.width
            val h = (crop.bottom - crop.top) * size.height
            val shade = Color.Black.copy(alpha = .75f)
            drawRect(shade, size = Size(size.width, top))
            drawRect(shade, Offset(0f, top + h), Size(size.width, size.height - top - h))
            drawRect(shade, Offset(0f, top), Size(left, h))
            drawRect(shade, Offset(left + w, top), Size(size.width - left - w, h))
            for (i in 0..3) {
                val line = if (i == 0 || i == 3) 4f else 1f
                val x = left + w * i / 3
                val y = top + h * i / 3
                drawLine(Color.White, Offset(x, top), Offset(x, top + h), line)
                drawLine(Color.White, Offset(left, y), Offset(left + w, y), line)
            }
        }
    }
}
