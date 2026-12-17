package com.miniocean404.sdk.qrcode

import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

private val formatsById =
    mapOf(
        Barcode.FORMAT_QR_CODE to "QR_CODE",
        Barcode.FORMAT_AZTEC to "AZTEC",
        Barcode.FORMAT_CODABAR to "CODABAR",
        Barcode.FORMAT_CODE_39 to "CODE_39",
        Barcode.FORMAT_CODE_93 to "CODE_93",
        Barcode.FORMAT_CODE_128 to "CODE_128",
        Barcode.FORMAT_DATA_MATRIX to "DATA_MATRIX",
        Barcode.FORMAT_EAN_8 to "EAN_8",
        Barcode.FORMAT_EAN_13 to "EAN_13",
        Barcode.FORMAT_ITF to "ITF",
        Barcode.FORMAT_PDF417 to "PDF_417",
        Barcode.FORMAT_UPC_A to "UPC_A",
        Barcode.FORMAT_UPC_E to "UPC_E",
    )

public class MlKitDecoder(
    formats: Set<String> = emptySet(),
) : ScanDecoder {
    private val scanner =
        BarcodeScanning.getClient(
            BarcodeScannerOptions
                .Builder()
                .enableAllPotentialBarcodes()
                .apply {
                    val ids = formatsById.filterValues { it in formats }.keys
                    require(ids.size == formats.size) { "ML Kit 不支持部分指定格式" }
                    if (ids.isNotEmpty()) setBarcodeFormats(ids.first(), *ids.drop(1).toIntArray())
                }.build(),
        )

    override var suggestZoom: Boolean = false
        private set

    override fun decode(
        luminance: ByteArray,
        width: Int,
        height: Int,
    ): List<ScanCode> {
        require(width > 0 && height > 0 && width.toLong() * height == luminance.size.toLong())
        val nv21 = luminance.copyOf(luminance.size + 2 * ((width + 1) / 2) * ((height + 1) / 2))
        nv21.fill(128.toByte(), luminance.size)
        val input = InputImage.fromByteArray(nv21, width, height, 0, InputImage.IMAGE_FORMAT_NV21)
        val detected = Tasks.await(scanner.process(input))
        suggestZoom = detected.any { it.rawValue == null && it.boundingBox?.contains(width / 2, height / 2) == true }
        return detected.mapNotNull { barcode ->
            val value = barcode.rawValue ?: return@mapNotNull null
            val box = barcode.boundingBox
            ScanCode(
                value,
                formatsById[barcode.format] ?: "UNKNOWN",
                (box?.exactCenterX() ?: width / 2f) / width,
                (box?.exactCenterY() ?: height / 2f) / height,
            )
        }
    }

    override fun close(): Unit = scanner.close()
}
