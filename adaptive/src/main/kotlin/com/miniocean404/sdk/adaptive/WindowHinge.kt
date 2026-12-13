package com.miniocean404.sdk.adaptive

import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width

public enum class HingeOrientation { Vertical, Horizontal }

/** Physical coordinates relative to the application window, in dp. A fold can be a zero-width line. */
public data class WindowHinge(
    public val bounds: DpRect,
    public val orientation: HingeOrientation,
    public val isSeparating: Boolean,
    public val isOccluding: Boolean,
    public val isHalfOpened: Boolean,
)

public data class AdaptiveWindowInfo(
    public val size: AdaptiveWindowSize,
    public val hinges: List<WindowHinge>,
) {
    /** Equal-area panes prefer the physical top, then the physical left, in either layout direction. */
    public fun largestPaneIn(bounds: DpRect): DpRect? =
        panesIn(bounds).maxWithOrNull(
            compareBy<DpRect> { it.width.value * it.height.value }.thenByDescending { it.top }.thenByDescending { it.left },
        )

    /** Splits the given window-relative content rectangle at separating folds and fully occluding hinges. */
    public fun panesIn(bounds: DpRect): List<DpRect> {
        if (bounds.left >= bounds.right || bounds.top >= bounds.bottom) return emptyList()
        return hinges.fold(listOf(bounds)) { panes, hinge ->
            if (hinge.isSeparating || hinge.isOccluding) panes.flatMap { hinge.split(it) } else panes
        }
    }
}

private fun WindowHinge.split(pane: DpRect): List<DpRect> {
    if (bounds.right <= pane.left || bounds.left >= pane.right ||
        bounds.bottom <= pane.top || bounds.top >= pane.bottom
    ) {
        return listOf(pane)
    }

    return buildList {
        when (orientation) {
            HingeOrientation.Vertical -> {
                if (pane.left < bounds.left) add(pane.copy(right = bounds.left))
                if (bounds.right < pane.right) add(pane.copy(left = bounds.right))
            }

            HingeOrientation.Horizontal -> {
                if (pane.top < bounds.top) add(pane.copy(bottom = bounds.top))
                if (bounds.bottom < pane.bottom) add(pane.copy(top = bounds.bottom))
            }
        }
    }
}
