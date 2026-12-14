package com.miniocean404.sdk.qrcode

/**
 * 生成参数。颜色以不带 "#" 的 6 位十六进制保存，便于文本输入与二维码编码共用。
 */
public data class QrGenerationOptions(
    public val text: String = "",
    public val errorCorrection: QrErrorCorrection = QrErrorCorrection.Medium,
    public val foregroundHex: String = "000000",
    public val backgroundHex: String = "FFFFFF",
    public val logoUri: String? = null,
)

/**
 * zxing 的纠错级别，标签直接用于分段控件。
 */
public enum class QrErrorCorrection(
    public val label: String,
) {
    Low("L · 7%"),
    Medium("M · 15%"),
    Quartile("Q · 25%"),
    High("H · 30%"),
}

/**
 * 二维码识别结果。
 */
public data class QrScanResult(
    public val content: String,
    public val format: String,
)
