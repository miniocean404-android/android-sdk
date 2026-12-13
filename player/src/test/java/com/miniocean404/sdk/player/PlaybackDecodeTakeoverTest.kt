package com.miniocean404.sdk.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackDecodeTakeoverTest {
    private val fallback = PlaybackAttemptState(hasAutoSwitchedDecode = true, autoSwitchedDecodeOld = "硬解码")

    @Test
    fun unchangedPreferenceKeepsTheWorkingDecoderAcrossBothHandovers() {
        val fullscreen = fallback.decodeForTakeover("软解码", "硬解码")
        val inline = fullscreen.state.decodeForTakeover(fullscreen.value, "硬解码")

        assertEquals("软解码", fullscreen.value)
        assertEquals("软解码", inline.value)
        assertEquals("硬解码", inline.state.autoSwitchedDecodeOld)
    }

    @Test
    fun changedGlobalPreferenceReplacesFallbackAndRemainsEditable() {
        val chosen = fallback.decodeForTakeover("软解码", "软解码")

        assertNull(chosen.state.autoSwitchedDecodeOld)
        assertFalse(chosen.state.hasAutoSwitchedDecode)
        assertEquals("硬解码", chosen.state.decodeForTakeover(chosen.value, "硬解码").value)
    }

    @Test
    fun perTitleChoiceSurvivesTakeoverButNewSessionUsesItsOwnPreference() {
        assertEquals("软解码", PlaybackAttemptState().decodeForTakeover("软解码", null).value)
        assertEquals("硬解码", fallback.beginSession().decodeForTakeover("软解码", "硬解码").value)
    }
}
