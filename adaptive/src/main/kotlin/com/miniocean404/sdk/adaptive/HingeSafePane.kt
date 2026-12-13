package com.miniocean404.sdk.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.recalculateWindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.floor

/** Fills a bounded slot and lays out content in its largest continuous pane. Insets belong to the caller. */
@Composable
public fun HingeSafePane(
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val window = currentAdaptiveWindow()
    val blocked = window.hinges.any { it.isSeparating || it.isOccluding }
    var bounds by remember(blocked) { mutableStateOf(Rect.Zero) }
    val position =
        if (blocked) {
            Modifier.onGloballyPositioned {
                bounds = it.boundsInWindow(clipBounds = false)
            }
        } else {
            Modifier
        }
    val paneInsets = if (blocked) Modifier.recalculateWindowInsets() else Modifier
    Layout(
        modifier = modifier.then(position),
        content = { Box(paneInsets.clipToBounds(), content = content) },
    ) { children, constraints ->
        require(constraints.hasBoundedWidth && constraints.hasBoundedHeight) {
            "HingeSafePane needs a bounded width and height; received $constraints"
        }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val pane = if (blocked) window.localPane(bounds, IntSize(width, height), this) else IntRect(0, 0, width, height)
        val child = if (pane.isEmpty) null else children.single().measure(Constraints.fixed(pane.width, pane.height))
        layout(width, height) { child?.place(pane.left, pane.top) }
    }
}

/** Map window coordinates back to this slot, including translation and axis-aligned scaling. */
internal fun AdaptiveWindowInfo.localPane(
    bounds: Rect,
    sizePx: IntSize,
    density: Density,
): IntRect {
    if (bounds.isEmpty) return IntRect.Zero
    val frame = with(density) { DpRect(bounds.left.toDp(), bounds.top.toDp(), bounds.right.toDp(), bounds.bottom.toDp()) }
    val pane = largestPaneIn(frame) ?: return IntRect.Zero
    val frameWidth = frame.right.value.toDouble() - frame.left.value
    val frameHeight = frame.bottom.value.toDouble() - frame.top.value
    val left = ceil((pane.left.value.toDouble() - frame.left.value) * sizePx.width / frameWidth).toInt()
    val top = ceil((pane.top.value.toDouble() - frame.top.value) * sizePx.height / frameHeight).toInt()
    val right = floor((pane.right.value.toDouble() - frame.left.value) * sizePx.width / frameWidth).toInt()
    val bottom = floor((pane.bottom.value.toDouble() - frame.top.value) * sizePx.height / frameHeight).toInt()
    return IntRect(left, top, right.coerceAtLeast(left), bottom.coerceAtLeast(top))
}
