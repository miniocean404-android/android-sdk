package com.miniocean404.sdk.adaptive

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/** A host can share one observation across its navigation tree or supply a window to a preview. */
public val LocalAdaptiveWindow: ProvidableCompositionLocal<AdaptiveWindowInfo?> = compositionLocalOf { null }

@Composable
public fun currentAdaptiveWindow(): AdaptiveWindowInfo {
    LocalAdaptiveWindow.current?.let { return it }
    val density = LocalDensity.current
    val pixels = LocalWindowInfo.current.containerSize
    val size =
        remember(pixels, density) {
            with(density) { classifyWindowSize(pixels.width.toDp(), pixels.height.toDp()) }
        }
    val activity = LocalActivity.current
    val hinges =
        if (activity == null) {
            emptyList()
        } else {
            val layouts = remember(activity) { WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity) }
            val layout by layouts.collectAsStateWithLifecycle(initialValue = null)
            remember(layout, density) {
                layout
                    ?.displayFeatures
                    .orEmpty()
                    .filterIsInstance<FoldingFeature>()
                    .map { it.toHinge(density) }
            }
        }
    return remember(size, hinges) { AdaptiveWindowInfo(size, hinges) }
}

private fun FoldingFeature.toHinge(density: Density): WindowHinge {
    val rect = bounds
    return WindowHinge(
        bounds = with(density) { DpRect(rect.left.toDp(), rect.top.toDp(), rect.right.toDp(), rect.bottom.toDp()) },
        orientation = if (orientation == FoldingFeature.Orientation.VERTICAL) HingeOrientation.Vertical else HingeOrientation.Horizontal,
        isSeparating = isSeparating,
        isOccluding = occlusionType == FoldingFeature.OcclusionType.FULL,
        isHalfOpened = state == FoldingFeature.State.HALF_OPENED,
    )
}
