package com.miniocean404.sdk.adaptive

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass

public enum class WindowWidthClass { Compact, Medium, Expanded }

public enum class WindowHeightClass { Compact, Medium, Expanded }

@ConsistentCopyVisibility
public data class AdaptiveWindowSize internal constructor(
    public val width: Dp,
    public val height: Dp,
) {
    init {
        require(width.value.isFinite() && width >= 0.dp && height.value.isFinite() && height >= 0.dp) {
            "Expected finite, non-negative layout dimensions in dp, got width=$width, height=$height"
        }
    }

    public val widthClass: WindowWidthClass =
        when {
            width >= WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND.dp -> WindowWidthClass.Expanded
            width >= WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp -> WindowWidthClass.Medium
            else -> WindowWidthClass.Compact
        }

    public val heightClass: WindowHeightClass =
        when {
            height >= WindowSizeClass.HEIGHT_DP_EXPANDED_LOWER_BOUND.dp -> WindowHeightClass.Expanded
            height >= WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND.dp -> WindowHeightClass.Medium
            else -> WindowHeightClass.Compact
        }
}

/** Classifies a window or a bounded local slot, retaining fractional dp at each breakpoint. */
public fun classifyWindowSize(
    width: Dp,
    height: Dp,
): AdaptiveWindowSize = AdaptiveWindowSize(width, height)
