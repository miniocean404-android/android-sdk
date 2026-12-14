package com.miniocean404.sdk.components.mini

import androidx.compose.ui.text.font.FontFamily

/**
 * 字体族。首版不打包第三方字体文件，使用系统无衬线字体保证中英文覆盖和安装包体积可控。
 */
public object MiniFontFamily {
    public val sans: FontFamily = FontFamily.SansSerif
    public val mono: FontFamily = FontFamily.Monospace
}
