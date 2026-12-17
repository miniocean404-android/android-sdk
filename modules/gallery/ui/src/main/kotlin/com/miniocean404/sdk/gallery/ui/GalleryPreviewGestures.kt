package com.miniocean404.sdk.gallery.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.input.pointer.PointerInputScope
import com.miniocean404.sdk.gallery.GalleryCrop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal class PreviewTransform(
    val viewport: Size,
    source: Size,
    cover: Boolean,
    crop: GalleryCrop? = null,
) {
    private val xRatio = viewport.width / source.width
    private val yRatio = viewport.height / source.height
    val fitted = source * min(xRatio, yRatio)
    val minimum = if (cover) max(xRatio, yRatio) / min(xRatio, yRatio) else 1f
    var scale by mutableFloatStateOf(minimum)
    var offset by mutableStateOf(Offset.Zero)
    var pull by mutableFloatStateOf(0f)
    var slide by mutableFloatStateOf(0f)

    init {
        if (cover && crop != null) {
            val width = viewport.width / (crop.right - crop.left)
            val height = viewport.height / (crop.bottom - crop.top)
            scale = min(width / fitted.width, height / fitted.height).coerceIn(minimum, minimum * 8)
            adjust(
                Offset(
                    (1 - crop.left - crop.right) * fitted.width * scale / 2,
                    (1 - crop.top - crop.bottom) * fitted.height * scale / 2,
                ),
                1f,
                viewport.center,
            )
        }
    }

    suspend fun zoomTo(
        target: Float,
        pivot: Offset = viewport.center,
    ) {
        animate(scale, target, animationSpec = tween(185)) { value, _ ->
            adjust(Offset.Zero, value / scale, pivot)
        }
        // 乘除舍入可能使回弹停在最小值上方，阻止下一次下拉返回。
        scale = target
        adjust(Offset.Zero, 1f, viewport.center)
    }

    private fun extent(): Offset =
        Offset(
            max(0f, (fitted.width * scale - viewport.width) / 2),
            max(0f, (fitted.height * scale - viewport.height) / 2),
        )

    fun adjust(
        pan: Offset,
        zoom: Float,
        center: Offset,
    ) {
        val previous = scale
        scale = (previous * zoom).coerceIn(minimum * 0.75f, minimum * 8)
        val pivot = center - viewport.center
        val next = (offset - pivot) * (scale / previous) + pivot + pan
        val limit = extent()
        offset = Offset(next.x.coerceIn(-limit.x, limit.x), next.y.coerceIn(-limit.y, limit.y))
    }

    fun canPage(direction: Int): Boolean = -direction * offset.x >= extent().x - 0.5f

    fun canPull(): Boolean = scale <= minimum && offset.y >= extent().y - 0.5f

    fun crop(): Rect {
        val image = fitted * scale
        val left = ((image.width - viewport.width) / 2 - offset.x) / image.width
        val top = ((image.height - viewport.height) / 2 - offset.y) / image.height
        return Rect(
            left.coerceAtLeast(0f),
            top.coerceAtLeast(0f),
            (left + viewport.width / image.width).coerceAtMost(1f),
            (top + viewport.height / image.height).coerceAtMost(1f),
        )
    }
}

internal suspend fun PointerInputScope.previewGestures(
    transform: PreviewTransform,
    onStart: () -> Unit,
    onRelease: (page: Int, dismiss: Boolean) -> Unit,
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        onStart()
        // 只在按下时判断边界，避免一次拖动同时触发平移和翻页。
        val next = transform.canPage(1)
        val previous = transform.canPage(-1)
        var total = Offset.Zero
        var zooming = false
        var dragging = false
        var direction = 0
        var pulling = false
        do {
            val event = awaitPointerEvent()
            val fingers = event.changes.count { it.pressed }
            if (fingers == 0) break
            val delta = event.calculatePan()
            total += delta
            if (fingers > 1) {
                zooming = true
                direction = 0
                transform.slide = 0f
                pulling = false
                transform.pull = 0f
            }
            if (!dragging && !zooming && total.getDistance() > viewConfiguration.touchSlop) {
                val horizontal = abs(total.x) > abs(total.y)
                direction =
                    when {
                        horizontal && total.x < 0 && next -> 1
                        horizontal && total.x > 0 && previous -> -1
                        else -> 0
                    }
                pulling = !horizontal && total.y > 0 && transform.canPull()
                dragging = true
            }
            if (dragging || zooming) {
                event.changes.forEach { it.consume() }
                when {
                    pulling -> {
                        transform.pull = max(0f, total.y)
                    }

                    direction != 0 -> {
                        transform.slide = -direction * (-direction * total.x).coerceIn(0f, size.width.toFloat())
                    }

                    else -> {
                        val pivot = event.calculateCentroid(useCurrent = false)
                        if (pivot != Offset.Unspecified && pivot.x.isFinite()) {
                            transform.adjust(delta, event.calculateZoom(), pivot)
                        }
                    }
                }
            }
        } while (true)
        val page = if (abs(transform.slide) > size.width * 0.13f) direction else 0
        onRelease(page, transform.pull > size.height * 0.16f)
    }
}
