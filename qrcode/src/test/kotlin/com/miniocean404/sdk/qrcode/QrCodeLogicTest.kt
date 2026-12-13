package com.miniocean404.sdk.qrcode

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeLogicTest {
    @Test
    fun blankInputIsRejected() {
        assertNotNull(validateQrOptions(QrGenerationOptions(text = "   ")))
    }

    @Test
    fun identicalColorsAreRejectedWithReason() {
        val error =
            validateQrOptions(
                QrGenerationOptions(text = "https://example.com", foregroundHex = "FFFFFF", backgroundHex = "ffffff"),
            )
        assertNotNull(error)
        assertTrue(error.orEmpty().contains("相同"))
    }

    @Test
    fun lowContrastColorsAreRejected() {
        val error =
            validateQrOptions(
                QrGenerationOptions(text = "hello", foregroundHex = "888888", backgroundHex = "999999"),
            )
        assertNotNull(error)
        assertTrue(error.orEmpty().contains("对比度"))
    }

    @Test
    fun validOptionsPass() {
        val error =
            validateQrOptions(
                QrGenerationOptions(text = "https://example.com", foregroundHex = "0F172A", backgroundHex = "FFFFFF"),
            )
        assertNull(error)
        assertTrue(canGenerateQr(QrGenerationOptions(text = "abc")))
    }

    @Test
    fun invalidHexIsReported() {
        val error =
            validateQrOptions(
                QrGenerationOptions(text = "abc", foregroundHex = "ZZZZZZ", backgroundHex = "FFFFFF"),
            )
        assertNotNull(error)
        assertTrue(error.orEmpty().contains("前景色"))
        assertNull(parseQrArgb("#12"))
        assertNull(parseQrArgb("GGGGGG"))
    }

    @Test
    fun hexParsingHandlesPrefixAndCase() {
        val color = parseQrArgb("#aBcDeF")
        assertNotNull(color)
        assertEquals("ABCDEF", normalizeHexColor(" #abcdef "))
        assertEquals("ABCDEF", normalizeHexColor("0xABCDEF"))
    }

    @Test
    fun contrastUsesRelativeLuminance() {
        val blackWhite = colorContrast("000000", "FFFFFF")
        assertTrue(blackWhite > 20.0)
        assertEquals(1.0, colorContrast("000000", "000000"), 0.001)
    }

    @Test
    fun errorCorrectionMapsToZxingLevels() {
        assertEquals(ErrorCorrectionLevel.L, toZxingErrorCorrection(QrErrorCorrection.Low))
        assertEquals(ErrorCorrectionLevel.M, toZxingErrorCorrection(QrErrorCorrection.Medium))
        assertEquals(ErrorCorrectionLevel.Q, toZxingErrorCorrection(QrErrorCorrection.Quartile))
        assertEquals(ErrorCorrectionLevel.H, toZxingErrorCorrection(QrErrorCorrection.High))
    }
}
