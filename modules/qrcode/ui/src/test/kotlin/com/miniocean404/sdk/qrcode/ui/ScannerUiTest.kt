package com.miniocean404.sdk.qrcode.ui

import androidx.compose.ui.geometry.Offset
import com.miniocean404.sdk.qrcode.ScanCode
import com.miniocean404.sdk.qrcode.content
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScannerUiTest {
    @Test
    fun beamEntersSoftlyAndKeepsItsLowerFade() {
        assertEquals(0f, beamOpacity(0f), .001f)
        assertTrue(beamOpacity(.1f) < .02f)
        assertTrue(beamOpacity(.2f) in 0.02f..0.15f)
        assertEquals(1f, beamOpacity(.5f), .001f)
        assertEquals(.5f, beamOpacity(.9f), .001f)
        assertEquals(0f, beamOpacity(1f), .001f)
    }

    @Test
    fun markersStayOnTheImageWithPortraitAndLandscapeLetterboxing() {
        val left = ScanCode("same", "QR_CODE", .25f, .75f)
        val right = left.copy(x = .75f)
        assertEquals(Offset(-100f, 50f), left.markerOffset(1024, 512, 400f, 800f))
        assertEquals(Offset(100f, 50f), right.markerOffset(1024, 512, 400f, 800f))
        assertEquals(Offset(50f, 100f), right.markerOffset(512, 1024, 800f, 400f))
    }

    @Test
    fun actionsRespectDecodedTypeAndKeepCustomSchemesInert() {
        fun actions(text: String) = ScanCode(text, "QR_CODE").content.actions()
        assertEquals(listOf(ScanAction.Open, ScanAction.Copy, ScanAction.Share), actions("https://example.org"))
        assertEquals(listOf(ScanAction.Copy, ScanAction.Share), actions("custom://example.org"))
        assertEquals(listOf(ScanAction.Connect, ScanAction.Copy), actions("WIFI:T:nopass;S:sample;;"))
        assertEquals(listOf(ScanAction.Dial, ScanAction.AddContact, ScanAction.Copy), actions("tel:12345"))
    }
}
