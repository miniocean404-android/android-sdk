package com.miniocean404.sdk.qrcode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrCodecTest {
    @Test
    fun generatedPixelsDecodeFromLuminanceAndArgb() {
        val text = "二维码往返\nhttps://example.com/?q=相册&n=42"
        val pixels =
            encodeQrPixels(
                QrGenerationOptions(
                    text = text,
                    errorCorrection = QrErrorCorrection.High,
                    foregroundHex = "#0f172a",
                    backgroundHex = "0xFFF7ED",
                ),
            )
        assertEquals(768, pixels.size)
        assertEquals(0xFFFFF7ED.toInt(), pixels.argb.first())
        val luminance =
            ByteArray(pixels.argb.size) { index ->
                val argb = pixels.argb[index]
                val red = (argb ushr 16) and 255
                val green = (argb ushr 8) and 255
                val blue = argb and 255
                ((red + 2 * green + blue) / 4).toByte()
            }
        val expected = QrScanResult(text, "QR_CODE")
        assertEquals(expected, decodeQrFromLuminance(luminance, pixels.size, pixels.size))
        assertEquals(expected, decodeQrFromArgb(pixels.argb, pixels.size, pixels.size))
    }

    @Test
    fun blankCameraFrameHasNoResult() {
        assertNull(decodeQrFromLuminance(ByteArray(64 * 64), 64, 64))
    }
}
