package com.miniocean404.sdk.player.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlayerStateTest {
    @Test
    fun switchingWhileBufferingKeepsPlaybackIntentButDropsOldDecoderState() {
        val source =
            PlayerState(
                engine = PlayerEngineType.EXO,
                positionMs = 4567,
                durationMs = 10000,
                speed = 1.5f,
                playWhenReady = true,
                isBuffering = true,
                videoWidth = 1280,
                videoHeight = 720,
            )
        val next = source.resumeOn(PlayerEngineType.IJK)
        assertEquals(
            PlayerState(PlayerEngineType.IJK, positionMs = 4567, speed = 1.5f, playWhenReady = true, isBuffering = true),
            next,
        )
        val custom = PlayerEngineType("custom")
        assertEquals(
            PlayerState(custom, positionMs = 4567, speed = 1.5f, isBuffering = true),
            next.copy(playWhenReady = false).resumeOn(custom),
        )
        assertEquals(
            PlayerState(custom, speed = 1.5f, isBuffering = true),
            source.copy(ended = true).resumeOn(custom),
        )
    }

    @Test
    fun sourceSnapshotsRequestHeadersAndRejectsLineBreaks() {
        val headers = mutableMapOf("Referer" to "https://example.com/")
        val source = PlayerSource("https://example.com/video.mp4", headers)
        headers.clear()
        assertEquals("https://example.com/", source.headers["Referer"])
        assertThrows(IllegalArgumentException::class.java) {
            PlayerSource(source.uri, mapOf("Referer" to "a\r\nOther: b"))
        }
    }
}
