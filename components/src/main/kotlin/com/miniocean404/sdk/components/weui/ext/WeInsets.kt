package com.miniocean404.sdk.components.weui.ext

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * 系统栏兜底高度。仅当系统真实上报高度 ≤ 0 时启用。
 *
 * 背景：部分国产 ROM 的自由窗口/小窗模式下，窗口不覆盖系统栏，
 * `statusBars`/`navigationBars` insets 会上报 0，导致页面内容贴住窗口边缘。
 */
public object WeInsetsFallback {
    /** 状态栏（通知栏）兜底高度。 */
    public val STATUS_BAR: Dp = 24.dp

    /** 导航栏兜底高度。对齐 MIUI 小窗的手势条区域（实测小窗期望内容 inset 下沿 ≈ 23dp）。 */
    public val NAVIGATION_BAR: Dp = 24.dp
}

/**
 * 状态栏 insets：真实高度 ≤ 0 时取 [WeInsetsFallback.STATUS_BAR] 兜底。
 */
@Composable
public fun weStatusBarInsets(): WindowInsets {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)
    return if (top > 0) {
        WindowInsets.statusBars
    } else {
        WindowInsets(top = with(density) { WeInsetsFallback.STATUS_BAR.roundToPx() })
    }
}

/**
 * 导航栏 insets：真实高度 ≤ 0 时取 [WeInsetsFallback.NAVIGATION_BAR] 兜底。
 */
@Composable
public fun weNavigationBarInsets(): WindowInsets {
    val density = LocalDensity.current
    val bottom = WindowInsets.navigationBars.getBottom(density)
    return if (bottom > 0) {
        WindowInsets.navigationBars
    } else {
        WindowInsets(bottom = with(density) { WeInsetsFallback.NAVIGATION_BAR.roundToPx() })
    }
}

/**
 * 系统栏 insets（左右栏保留系统真实值，上下栏各自兜底）。
 */
@Composable
public fun weSystemBarsInsets(): WindowInsets {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val base = WindowInsets.systemBars
    val status = weStatusBarInsets().getTop(density)
    val navigation = weNavigationBarInsets().getBottom(density)
    return WindowInsets(
        left = base.getLeft(density, layoutDirection),
        top = status,
        right = base.getRight(density, layoutDirection),
        bottom = navigation,
    )
}

/**
 * 状态栏留白，带小窗模式兜底。
 */
@Composable
public fun Modifier.weStatusBarPadding(): Modifier = windowInsetsPadding(weStatusBarInsets())

/**
 * 导航栏留白，带小窗模式兜底。
 */
@Composable
public fun Modifier.weNavigationBarPadding(): Modifier = windowInsetsPadding(weNavigationBarInsets())

/**
 * 导航栏区域高度的 Dp 值（带小窗模式兜底）。供 LazyColumn contentPadding 等需要数值参与布局的场景。
 */
@Composable
public fun weNavigationBarBottomInset(): Dp =
    with(LocalDensity.current) {
        weNavigationBarInsets().getBottom(this).toDp()
    }

/**
 * 页面滚动内容的底部留白。配合去掉了底部硬留白的 [WePage] 使用：
 * 滚动内容可以延伸到手势条（系统导航栏）下方，滚动到底时末项仍完整可见。
 */
@Composable
public fun WeBottomBarSpacer(modifier: Modifier = Modifier) {
    Spacer(modifier.windowInsetsPadding(weNavigationBarInsets()))
}

/**
 * 系统栏留白（四边），带小窗模式兜底。
 */
@Composable
public fun Modifier.weSystemBarsPadding(): Modifier = windowInsetsPadding(weSystemBarsInsets())

/**
 * 导航栏高度的 PaddingValues，带小窗模式兜底；供需要以数值参与布局的场景使用。
 */
@Composable
public fun weNavigationBarPaddingValues(): androidx.compose.foundation.layout.PaddingValues = weNavigationBarInsets().asPaddingValues()
