package com.miniocean404.sdk.qrcode

import kotlin.math.max
import kotlin.math.min

/**
 * 校验生成输入。
 *
 * @param options 当前生成参数
 * @returns 可展示的就地错误；null 表示可以生成
 */
public fun validateQrOptions(options: QrGenerationOptions): String? {
    if (options.text.isBlank()) return "请输入要生成二维码的文本或网址"
    if (options.foregroundHex.equals(options.backgroundHex, ignoreCase = true)) {
        return "前景色与背景色不能相同，否则二维码无法被扫描"
    }
    if (parseQrArgb(options.foregroundHex) == null) return "前景色格式无效，请填写 6 位十六进制颜色"
    if (parseQrArgb(options.backgroundHex) == null) return "背景色格式无效，请填写 6 位十六进制颜色"
    if (colorContrast(options.foregroundHex, options.backgroundHex) < MIN_QR_CONTRAST) {
        return "前景色与背景色对比度太低，请选择更深的文字色或更浅的背景色"
    }
    return null
}

/**
 * 判断下一步操作是否可用。
 *
 * @param options 当前生成参数
 * @returns true 表示参数合法
 */
public fun canGenerateQr(options: QrGenerationOptions): Boolean = validateQrOptions(options) == null

/**
 * 解析不带 "#" 的 6 位十六进制颜色。
 *
 * @param input 用户输入或持久化值，可带前导 "#"
 * @returns 解析后的颜色；格式错误返回 null
 */
public fun parseQrArgb(input: String): Int? {
    val normalized = normalizeHexColor(input)
    if (normalized.length != 6) return null
    if (!normalized.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    val value = normalized.toLongOrNull(16) ?: return null
    return (0xFF000000 or value).toInt()
}

/**
 * 归一化颜色文本为 6 位大写十六进制。
 *
 * @param input 原始输入
 * @returns 去掉 "#" 并转大写的文本；非法字符原样保留以便用户修正
 */
public fun normalizeHexColor(input: String): String =
    input
        .trim()
        .removePrefix("#")
        .removePrefix("0x")
        .uppercase()

/**
 * 计算 WCAG 相对亮度对比度。
 *
 * @param foregroundHex 前景色
 * @param backgroundHex 背景色
 * @returns 1 到 21 之间的对比度；无法解析时返回 1
 */
public fun colorContrast(
    foregroundHex: String,
    backgroundHex: String,
): Double {
    val foreground = parseQrArgb(foregroundHex) ?: return 1.0
    val background = parseQrArgb(backgroundHex) ?: return 1.0
    val first = relativeLuminance(foreground)
    val second = relativeLuminance(background)
    val lighter = max(first, second)
    val darker = min(first, second)
    return (lighter + 0.05) / (darker + 0.05)
}

/**
 * 生成无 logo 时的二维码像素边长，保证截图与分享清晰。
 *
 * @param contentLength 文本长度
 * @returns 像素边长
 */
public fun qrPixelSize(contentLength: Int): Int =
    when {
        contentLength <= 200 -> 768
        contentLength <= 600 -> 1024
        else -> 1280
    }

private const val MIN_QR_CONTRAST = 3.0

private fun relativeLuminance(argb: Int): Double {
    fun channel(shift: Int): Double {
        val normalized = (((argb ushr shift) and 0xFF) / 255f).toDouble()
        return if (normalized <= 0.03928) {
            normalized / 12.92
        } else {
            Math.pow((normalized + 0.055) / 1.055, 2.4)
        }
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}
