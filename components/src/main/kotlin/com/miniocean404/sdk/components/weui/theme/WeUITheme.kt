// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import com.miniocean404.sdk.components.mini.ThemeMode

/**
 * WeUI 主色，供公共组件与页面共享。
 */
public val PrimaryColor: Color = Color(0xFF07C160)

public val BorderColorLight: Color = Color(0x1A000000)
public val BorderColorDark: Color = Color(0x1AFFFFFF)
public val BackgroundColorLight: Color = Color(0xFFEDEDED)
public val BackgroundColorDark: Color = Color(0xFF111111)
public val OnBackgroundColorLight: Color = Color(0xFFFFFFFF)
public val OnBackgroundColorDark: Color = Color(0xFF191919)
public val DangerColorLight: Color = Color(0xFFFA5151)
public val DangerColorDark: Color = Color(0xFF9A0404)
public val WarningColor: Color = Color(254, 156, 1)
public val PlainColor: Color = Color(0xFFC7C6CD)
public val FontColorLight: Color = Color(0xE6000000)
public val FontColorDark: Color = Color(0xCCFFFFFF)
public val FontSecondaryColorLight: Color = Color(0x8C000000)
public val FontSecondaryColorDark: Color = Color(0x80FFFFFF)
public val FontLinkColor: Color = Color(0xFF576B95)

private val LightColorScheme =
    lightColorScheme(
        primary = PrimaryColor,
        onPrimary = FontColorLight,
        onSecondary = FontSecondaryColorLight,
        background = BackgroundColorLight,
        onBackground = OnBackgroundColorLight,
        surface = Color.White,
        onSurface = BackgroundColorLight,
        error = DangerColorLight,
        errorContainer = Color(0xFFFFFBE6),
        outline = BorderColorLight,
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = PrimaryColor,
        onPrimary = FontColorDark,
        onSecondary = FontSecondaryColorDark,
        background = BackgroundColorDark,
        onBackground = OnBackgroundColorDark,
        surface = Color.Black,
        onSurface = BackgroundColorDark,
        error = DangerColorDark,
        errorContainer = OnBackgroundColorDark,
        outline = BorderColorDark,
    )

/**
 * WeUI 公共组件的 Material3 主题桥接。
 *
 * @param themeMode 应用主题模式
 * @param content 页面内容
 */
@Composable
public fun WeUITheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val darkTheme =
        when (themeMode) {
            ThemeMode.System -> isSystemInDarkTheme()
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalTextStyle provides
                TextStyle(
                    platformStyle = PlatformTextStyle(false),
                ),
            content = content,
        )
    }
}
