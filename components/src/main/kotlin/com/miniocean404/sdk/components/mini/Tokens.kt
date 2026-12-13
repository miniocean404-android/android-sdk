package com.miniocean404.sdk.components.mini

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 语义色 token。浅色与深色各一套完整取值，页面只引用语义名，不直接写十六进制颜色。
 */
@Immutable
public data class MiniColors(
    val background: Color,
    val foreground: Color,
    val card: Color,
    val cardForeground: Color,
    val popover: Color,
    val popoverForeground: Color,
    val primary: Color,
    val primaryForeground: Color,
    val secondary: Color,
    val secondaryForeground: Color,
    val muted: Color,
    val mutedForeground: Color,
    val accent: Color,
    val accentForeground: Color,
    val destructive: Color,
    val destructiveForeground: Color,
    val border: Color,
    val input: Color,
    val ring: Color,
    val success: Color,
    val warning: Color,
    val overlay: Color,
    val link: Color,
)

internal val LightColors =
    MiniColors(
        background = Color(0xFFEDEDED),
        foreground = Color(0xE6000000),
        card = Color(0xFFFFFFFF),
        cardForeground = Color(0xE6000000),
        popover = Color(0xFFFFFFFF),
        popoverForeground = Color(0xE6000000),
        primary = Color(0xFF07C160),
        primaryForeground = Color(0xFFFFFFFF),
        secondary = Color(0x0D000000),
        secondaryForeground = Color(0xE6000000),
        muted = Color(0xFFEDEDED),
        mutedForeground = Color(0x8C000000),
        accent = Color(0x0D000000),
        accentForeground = Color(0xE6000000),
        destructive = Color(0xFFFA5151),
        destructiveForeground = Color(0xFFFFFFFF),
        border = Color(0x1A000000),
        input = Color(0x1A000000),
        ring = Color(0xFF07C160),
        success = Color(0xFF07C160),
        warning = Color(254, 156, 1),
        overlay = Color(0x99000000),
        link = Color(0xFF576B95),
    )

internal val DarkColors =
    MiniColors(
        background = Color(0xFF111111),
        foreground = Color(0xCCFFFFFF),
        card = Color(0xFF191919),
        cardForeground = Color(0xCCFFFFFF),
        popover = Color(0xFF191919),
        popoverForeground = Color(0xCCFFFFFF),
        primary = Color(0xFF07C160),
        primaryForeground = Color(0xFFFFFFFF),
        secondary = Color(0x1AFFFFFF),
        secondaryForeground = Color(0xCCFFFFFF),
        muted = Color(0xFF191919),
        mutedForeground = Color(0x80FFFFFF),
        accent = Color(0x1AFFFFFF),
        accentForeground = Color(0xCCFFFFFF),
        destructive = Color(0xFFFA5151),
        destructiveForeground = Color(0xFFFFFFFF),
        border = Color(0x1AFFFFFF),
        input = Color(0x1AFFFFFF),
        ring = Color(0xFF07C160),
        success = Color(0xFF07C160),
        warning = Color(254, 156, 1),
        overlay = Color(0xB3000000),
        link = Color(0xFF7D90B8),
    )

/**
 * 字体 token。字号以 sp 表示，字重沿用 Compose FontWeight。
 */
@Immutable
public data class MiniTypography(
    val display: androidx.compose.ui.text.TextStyle,
    val title: androidx.compose.ui.text.TextStyle,
    val heading: androidx.compose.ui.text.TextStyle,
    val body: androidx.compose.ui.text.TextStyle,
    val label: androidx.compose.ui.text.TextStyle,
    val caption: androidx.compose.ui.text.TextStyle,
)

internal val DefaultTypography =
    MiniTypography(
        display =
            androidx.compose.ui.text.TextStyle(
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
            ),
        title =
            androidx.compose.ui.text.TextStyle(
                fontSize = 20.sp,
                lineHeight = 32.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
            ),
        heading =
            androidx.compose.ui.text.TextStyle(
                fontSize = 17.sp,
                lineHeight = 24.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            ),
        body =
            androidx.compose.ui.text.TextStyle(
                fontSize = 17.sp,
                lineHeight = 24.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
            ),
        label =
            androidx.compose.ui.text.TextStyle(
                fontSize = 17.sp,
                lineHeight = 24.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
            ),
        caption =
            androidx.compose.ui.text.TextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
            ),
    )

/**
 * 间距 token。所有页面留白只引用这里的档位。
 */
public object MiniSpacing {
    public val xxs: Dp = 2.dp
    public val xs: Dp = 4.dp
    public val sm: Dp = 8.dp
    public val md: Dp = 12.dp
    public val lg: Dp = 16.dp
    public val xl: Dp = 24.dp
    public val xxl: Dp = 32.dp
    public val xxxl: Dp = 48.dp
    public val topBarActionInset: Dp = 10.dp
}

/**
 * 圆角 token。按钮 8、搜索 6、对话框 12，对应 WeUI 的圆角档。
 */
public object MiniRadius {
    public val sm: Dp = 6.dp
    public val md: Dp = 8.dp
    public val lg: Dp = 8.dp
    public val xl: Dp = 12.dp
    public val full: Dp = 999.dp
}

/**
 * 阴影 token。深色模式由 [MiniTheme] 统一降低阴影强度。
 */
@Immutable
public data class MiniShadows(
    val card: Dp,
    val raised: Dp,
    val overlay: Dp,
)

internal val LightShadows = MiniShadows(card = 0.dp, raised = 8.dp, overlay = 16.dp)
internal val DarkShadows = MiniShadows(card = 0.dp, raised = 0.dp, overlay = 0.dp)

@Immutable
public data class MiniFloatingShadows(
    val card: Shadow,
    val control: Shadow,
    val menu: Shadow,
)

internal val LightFloatingShadows =
    MiniFloatingShadows(
        card = Shadow(radius = 4.dp, color = Color(0x04000000), offset = DpOffset(0.dp, 1.dp)),
        control = Shadow(radius = 4.dp, color = Color(0x08000000), offset = DpOffset(0.dp, 1.dp)),
        menu = Shadow(radius = 6.dp, color = Color(0x10000000), offset = DpOffset(0.dp, 2.dp)),
    )

internal val DarkFloatingShadows =
    MiniFloatingShadows(
        card = Shadow(radius = 4.dp, color = Color(0x08000000), offset = DpOffset(0.dp, 1.dp)),
        control = Shadow(radius = 4.dp, color = Color(0x10000000), offset = DpOffset(0.dp, 1.dp)),
        menu = Shadow(radius = 6.dp, color = Color(0x18000000), offset = DpOffset(0.dp, 2.dp)),
    )

/**
 * 动效 token。页面转场与控件反馈共用同一组时长，避免各页面节奏不一致。
 * 保留已公开的属性名，供各功能模块继续使用。
 */
@Suppress("ktlint:standard:property-naming")
public object MiniMotion {
    public const val fast: Int = 150
    public const val normal: Int = 250
    public const val slow: Int = 400
    public const val pageEnter: Int = 320
}
