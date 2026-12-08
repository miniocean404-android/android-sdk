package com.miniocean404.sdk.qrcode

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** 方形二维码，ARGB 像素从左到右逐行排列。 */
public class QrCodePixels internal constructor(
    public val size: Int,
    public val argb: IntArray,
)

/** 生成二维码的 ARGB 像素，参数非法时抛出校验错误。 */
public fun encodeQrPixels(options: QrGenerationOptions): QrCodePixels {
    val error = validateQrOptions(options)
    require(error == null) { error.orEmpty() }
    val foreground = requireNotNull(parseQrArgb(options.foregroundHex))
    val background = requireNotNull(parseQrArgb(options.backgroundHex))
    val size = qrPixelSize(options.text.length)
    val hints =
        mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to toZxingErrorCorrection(options.errorCorrection),
            EncodeHintType.MARGIN to 2,
        )
    val matrix = QRCodeWriter().encode(options.text, BarcodeFormat.QR_CODE, size, size, hints)
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) {
            pixels[y * size + x] = if (matrix[x, y]) foreground else background
        }
    }
    return QrCodePixels(size, pixels)
}

internal fun toZxingErrorCorrection(level: QrErrorCorrection): ErrorCorrectionLevel =
    when (level) {
        QrErrorCorrection.Low -> ErrorCorrectionLevel.L
        QrErrorCorrection.Medium -> ErrorCorrectionLevel.M
        QrErrorCorrection.Quartile -> ErrorCorrectionLevel.Q
        QrErrorCorrection.High -> ErrorCorrectionLevel.H
    }

/** 读取紧密排列的 ARGB 图片像素。没有识别结果时返回 null。 */
public fun decodeQrFromArgb(
    pixels: IntArray,
    width: Int,
    height: Int,
): QrScanResult? {
    requireImageSize(width, height, pixels.size)
    return decode(RGBLuminanceSource(width, height, pixels))
}

/** 读取逐行紧密排列的亮度数据，每像素一字节。没有识别结果时返回 null。 */
public fun decodeQrFromLuminance(
    data: ByteArray,
    width: Int,
    height: Int,
): QrScanResult? {
    requireImageSize(width, height, data.size)
    return decode(PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false))
}

private fun requireImageSize(
    width: Int,
    height: Int,
    samples: Int,
) {
    require(width > 0 && height > 0 && width.toLong() * height <= samples) {
        "图像尺寸 $width×$height 与输入的 $samples 个像素不匹配"
    }
}

private fun decode(source: LuminanceSource): QrScanResult? {
    val hints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.CHARACTER_SET to "UTF-8")
    val result =
        try {
            MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), hints)
        } catch (_: NotFoundException) {
            return null
        }
    return QrScanResult(result.text, result.barcodeFormat.name)
}
