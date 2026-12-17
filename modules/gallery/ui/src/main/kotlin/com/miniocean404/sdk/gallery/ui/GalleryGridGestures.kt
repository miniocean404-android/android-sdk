package com.miniocean404.sdk.gallery.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.max

internal fun gridColumns(
    columns: Int,
    zoom: Float,
): Int =
    when {
        zoom > 1.22f -> (columns - 1).coerceAtLeast(3)
        zoom < 0.82f -> (columns + 1).coerceAtMost(5)
        else -> columns
    }

internal class GalleryDragSelection(
    startSelected: Boolean,
) {
    val adding = !startSelected
    private val visited = mutableSetOf<Int>()

    fun shouldChange(
        index: Int,
        selected: Boolean,
    ): Boolean = visited.add(index) && selected != adding
}

private fun LazyGridState.itemAt(point: Offset): LazyGridItemInfo? =
    layoutInfo.visibleItemsInfo.firstOrNull {
        point.x >= it.offset.x && point.x < it.offset.x + it.size.width &&
            point.y >= it.offset.y && point.y < it.offset.y + it.size.height
    }

internal suspend fun PointerInputScope.galleryGestures(
    grid: LazyGridState,
    multi: Boolean,
    columns: () -> Int,
    setColumns: (Int) -> Unit,
    isSelected: (Int) -> Boolean,
    select: (Int, Boolean) -> Unit,
) = coroutineScope {
    val handle = 40.dp.toPx()
    val edge = 52.dp.toPx()
    val step = 12.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val item = grid.itemAt(down.position) ?: return@awaitEachGesture
        val fromCheck = down.position.x >= item.offset.x + item.size.width - handle && down.position.y < item.offset.y + handle
        val drag = GalleryDragSelection(isSelected(item.index))
        var position = down.position
        var selecting = false
        var scrolling = false
        var pinching = false
        var zoom = 1f
        val started = down.uptimeMillis

        fun visit(index: Int) {
            if (drag.shouldChange(index, isSelected(index))) select(index, drag.adding)
        }

        fun visitPoint(point: Offset) {
            grid.itemAt(point)?.let { visit(it.index) }
        }
        var autoScroll: Job? = null
        try {
            while (true) {
                val canHold = multi && !selecting && !scrolling && !pinching
                val event =
                    if (canHold) {
                        val elapsed = currentEvent.changes.first().uptimeMillis - started
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis - elapsed) {
                            awaitPointerEvent(PointerEventPass.Initial)
                        }
                    } else {
                        awaitPointerEvent(PointerEventPass.Initial)
                    }
                if (event != null && (pinching || event.changes.count { it.pressed } > 1)) {
                    pinching = true
                    autoScroll?.cancel()
                    zoom *= event.calculateZoom()
                    val next = gridColumns(columns(), zoom)
                    if (next != columns()) {
                        setColumns(next)
                        zoom = 1f
                    }
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) break
                    continue
                }
                val finger = event?.changes?.firstOrNull { it.id == down.id }
                if (finger != null && !finger.pressed) {
                    if (selecting) finger.consume()
                    break
                }
                val target = finger?.position ?: position
                if (!selecting) {
                    if (event != null && (target - down.position).getDistance() < viewConfiguration.touchSlop) continue
                    if (!multi || scrolling || (event != null && !fromCheck)) {
                        scrolling = true
                        continue
                    }
                    selecting = true
                    visit(item.index)
                    autoScroll =
                        launch {
                            while (true) {
                                delay(16)
                                val delta =
                                    when {
                                        position.y < edge -> -step
                                        position.y > size.height - edge -> step
                                        else -> continue
                                    }
                                if (grid.scrollBy(delta) != 0f) {
                                    visitPoint(position.copy(y = position.y.coerceIn(0f, size.height - 1f)))
                                }
                            }
                        }
                }
                finger?.consume()
                // 快速斜滑时，两个触摸采样之间也可能跨过缩略图。
                val delta = target - position
                val samples = max(1, ceil(delta.getDistance() / (item.size.width * 0.2f).coerceAtLeast(1f)).toInt())
                for (i in 1..samples) visitPoint(position + delta * (i.toFloat() / samples))
                position = target
            }
        } finally {
            autoScroll?.cancel()
        }
    }
}
