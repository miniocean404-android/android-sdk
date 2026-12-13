package com.miniocean404.sdk.components.mini

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.weui.theme.WeUITheme

/**
 * 主题模式。`System` 跟随系统，`Light` / `Dark` 为手动选择。
 */
public enum class ThemeMode {
    System,
    Light,
    Dark,
}

/**
 * 设计系统主题配置集合，通过 [MiniTheme] 注入。
 */
@Immutable
public data class MiniThemeConfig(
    val colors: MiniColors,
    val typography: MiniTypography,
    val shadows: MiniShadows,
    val isDark: Boolean,
)

private val LocalMiniThemeConfig =
    staticCompositionLocalOf {
        MiniThemeConfig(
            colors = LightColors,
            typography = DefaultTypography,
            shadows = LightShadows,
            isDark = false,
        )
    }

/**
 * Mini Tool 的唯一主题入口。所有页面必须包裹在此主题内，以共享语义色、字体和阴影。
 *
 * @param themeMode 当前主题模式，由设置页持久化后传入
 * @param content 页面内容
 */
@Composable
public fun MiniTheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val isDark =
        when (themeMode) {
            ThemeMode.System -> isSystemInDarkTheme()
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }
    val config =
        MiniThemeConfig(
            colors = if (isDark) DarkColors else LightColors,
            typography = DefaultTypography,
            shadows = if (isDark) DarkShadows else LightShadows,
            isDark = isDark,
        )

    CompositionLocalProvider(LocalMiniThemeConfig provides config) {
        WeUITheme(themeMode = themeMode, content = content)
    }
}

@Composable
internal fun ProvideMiniAccent(
    accent: Color,
    onAccent: Color,
    content: @Composable () -> Unit,
) {
    val config = LocalMiniThemeConfig.current
    val colors = config.colors.copy(primary = accent, primaryForeground = onAccent, ring = accent)
    CompositionLocalProvider(LocalMiniThemeConfig provides config.copy(colors = colors)) {
        MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = accent), content = content)
    }
}

/**
 * 设计系统访问入口，只能在 [MiniTheme] 内使用。
 */
public object MiniTheme {
    public val colors: MiniColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMiniThemeConfig.current.colors

    public val typography: MiniTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalMiniThemeConfig.current.typography

    public val shadows: MiniShadows
        @Composable
        @ReadOnlyComposable
        get() = LocalMiniThemeConfig.current.shadows

    public val floatingShadows: MiniFloatingShadows
        @Composable
        @ReadOnlyComposable
        get() = if (isDark) DarkFloatingShadows else LightFloatingShadows

    public val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalMiniThemeConfig.current.isDark
}

/**
 * 把 dp 阴影转成像素，供 `Modifier.shadow` 与自绘组件共用。
 */
@Composable
public fun MiniShadows.px(value: Dp): Float = with(LocalDensity.current) { value.toPx() }

internal val MiniColors.surfaceAlpha: Color
    get() = card.copy(alpha = 0.92f)

internal val MiniSpacing.gutter: Dp
    get() = lg
