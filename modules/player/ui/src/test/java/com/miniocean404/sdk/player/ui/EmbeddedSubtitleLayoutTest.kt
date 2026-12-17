package com.miniocean404.sdk.player.ui

import androidx.media3.common.text.Cue
import androidx.media3.extractor.text.tx3g.Tx3gParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [35])
@RunWith(RobolectricTestRunner::class)
class EmbeddedSubtitleLayoutTest {
    @Test fun tx3gTextMovesByHalfAPercentAndReturnsToItsDecodedLine() {
        val packet = byteArrayOf(0, 9) + "P01 07-09".toByteArray()
        val cue = Tx3gParser(emptyList()).parseToLegacySubtitle(packet, 0, packet.size).getCues(0).single()
        assertEquals("P01 07-09", cue.text.toString())
        assertEquals(Cue.LINE_TYPE_FRACTION, cue.lineType)
        assertEquals(cue.line - 0.005f, cue.withPlaybackLayout(1f, 0.5f).line, 0.00001f)
        assertEquals(cue.line, cue.withPlaybackLayout(1f, 0f).line, 0f)
        assertEquals(cue.line + 0.005f, cue.withPlaybackLayout(1f, -0.5f).line, 0.00001f)
        assertEquals(1f, cue.withPlaybackLayout(1f, -80f).line, 0f)
        assertEquals(cue.line - 0.8f, cue.withPlaybackLayout(1f, 80f).line, 0.00001f)
        val unpositioned = Cue.Builder().setText("P01 07-09").build()
        assertSame(unpositioned, unpositioned.withPlaybackLayout(1f, 0.5f))
    }
}
