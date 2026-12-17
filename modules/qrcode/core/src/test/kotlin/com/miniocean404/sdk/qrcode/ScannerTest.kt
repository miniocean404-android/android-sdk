package com.miniocean404.sdk.qrcode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class ScannerTest {
    @Test
    fun identicalCodesRemainIndividuallySelectableAndRespectFormats() {
        val text = "https://example.org/扫一扫"
        val qr = encodeQrPixels(QrGenerationOptions(text))
        val size = qr.size
        val frame =
            ByteArray(size * size * 2) { index ->
                qr.argb[index / (2 * size) * size + index % size].toByte()
            }
        val codes =
            scanEngines
                .first()
                .create()
                .use { it.decode(frame, size * 2, size) }
                .sortedBy { it.x }
        assertEquals(2, codes.size)
        assertEquals(0.25f, codes.first().x, 0.01f)
        assertEquals(0.75f, codes.last().x, 0.01f)
        for (code in codes) {
            assertEquals(0.5f, code.y, 0.01f)
            assertEquals("QR_CODE", code.format)
            assertEquals(ScanContent.Link(text), code.content)
        }
        ZxingDecoder(setOf("CODE_128")).use {
            assertTrue(it.decode(frame, size * 2, size).isEmpty())
        }
    }

    @Test
    fun classifiesCommonResultsAndRetainsOtherSchemesAsText() {
        fun content(text: String) = ScanCode(text, "QR_CODE").content
        assertEquals(ScanContent.Wifi("test;wifi", "abc", "WPA"), content("WIFI:T:WPA;S:test\\;wifi;P:abc;;"))
        assertEquals(ScanContent.Phone("12345"), content("tel:12345"))
        assertEquals(ScanContent.Contact("Test", "12345", "a@test.org"), content("MECARD:N:Test;TEL:12345;EMAIL:a@test.org;;"))
        assertEquals(ScanContent.Product("4006381333931"), ScanCode("4006381333931", "EAN_13").content)
        assertEquals(ScanContent.Text, content("custom://example.org"))
        assertEquals(ScanContent.Text, content("https://name@example.org"))
        assertEquals(ScanContent.Text, content("https:///路径"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTruncatedLuminance() {
        ZxingDecoder().use { it.decode(ByteArray(15), 4, 4) }
    }
}
