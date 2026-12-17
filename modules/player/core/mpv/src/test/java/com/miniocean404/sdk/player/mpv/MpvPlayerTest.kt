package com.miniocean404.sdk.player.mpv

import com.miniocean404.sdk.player.api.PlayerEngineType
import com.miniocean404.sdk.player.api.PlayerState
import `is`.xyz.mpv.MPVNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MpvPlayerTest {
    @Test
    fun headerValuesRemainOneFieldEvenWithCommas() {
        val fields = headerFields(mapOf("Accept" to "video/mp4, video/webm"))
        assertEquals(1, fields.size())
        assertEquals("Accept: video/mp4, video/webm", fields[0]?.asString())
    }

    @Test
    fun onlyEofCompletesPlayback() {
        val playing = PlayerState(PlayerEngineType.MPV, 2500, 9000, playWhenReady = true, isPlaying = true)

        fun end(reason: String) = playing.endFile(MPVNode.MapNode(mapOf("reason" to MPVNode.StringNode(reason))))

        assertEquals(playing, end("redirect"))
        val failed = end("error")
        assertFalse(failed.ended)
        assertFalse(failed.isPlaying)
        assertTrue(failed.error != null)
        assertEquals(2500L, failed.positionMs)
        val ended = end("eof")
        assertTrue(ended.ended)
        assertFalse(ended.playWhenReady)
        assertEquals(9000L, ended.positionMs)
    }
}
