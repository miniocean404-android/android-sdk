package com.miniocean404.sdk.qrcode

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.Result
import com.google.zxing.ResultPointCallback
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import com.google.zxing.multi.qrcode.QRCodeMultiReader

public class ZxingDecoder(
    formats: Set<String> = emptySet(),
) : ScanDecoder {
    private val supported = formats.map(BarcodeFormat::valueOf)
    private val qr = QRCodeMultiReader()
    private val multi = GenericMultipleBarcodeReader(MultiFormatReader())
    private val candidates = mutableListOf<Float>()
    override var suggestZoom: Boolean = false
        private set

    private val hints =
        buildMap<DecodeHintType, Any> {
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
            put(DecodeHintType.TRY_HARDER, true)
            if (supported.isNotEmpty()) put(DecodeHintType.POSSIBLE_FORMATS, supported)
            put(DecodeHintType.NEED_RESULT_POINT_CALLBACK, ResultPointCallback { candidates += it.x })
        }

    override fun decode(
        luminance: ByteArray,
        width: Int,
        height: Int,
    ): List<ScanCode> {
        require(width > 0 && height > 0 && width.toLong() * height == luminance.size.toLong())
        val source = PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false)
        val image = BinaryBitmap(HybridBinarizer(source))
        candidates.clear()
        val results = mutableListOf<Result>()
        if (supported.isEmpty() || BarcodeFormat.QR_CODE in supported) {
            try {
                results += qr.decodeMultiple(image, hints)
            } catch (_: NotFoundException) {
                // 没有完整定位图案时仍可由通用扫描器解码。
            }
        }
        if (results.isEmpty() || supported.any { it != BarcodeFormat.QR_CODE } || supported.isEmpty()) {
            try {
                val all = multi.decodeMultiple(image, hints)
                if (results.isEmpty()) results += all else results += all.filter { it.barcodeFormat != BarcodeFormat.QR_CODE }
            } catch (_: NotFoundException) {
                // 普通取景帧可能没有码。
            }
        }
        suggestZoom = results.isEmpty() && candidates.size >= 2 && candidates.all { it in width * 0.35f..width * 0.65f }
        return results.map { result ->
            val points = result.resultPoints.orEmpty()
            // QR 的前三个定位点依次为左下、左上、右上。取对角线中点，避免向左上偏移。
            val centers =
                if (result.barcodeFormat == BarcodeFormat.QR_CODE && points.size >= 3) {
                    listOf(points[0], points[2])
                } else {
                    points.toList()
                }
            ScanCode(
                result.text,
                result.barcodeFormat.name,
                if (centers.isEmpty()) 0.5f else centers.map { it.x }.average().toFloat() / width,
                if (centers.isEmpty()) 0.5f else centers.map { it.y }.average().toFloat() / height,
            )
        }
    }
}
