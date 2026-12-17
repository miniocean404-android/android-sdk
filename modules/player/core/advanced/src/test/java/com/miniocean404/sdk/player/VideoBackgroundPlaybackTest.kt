package com.miniocean404.sdk.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoBackgroundPlaybackTest {
    @Test
    fun ordinaryVideoKeepsItsSessionUntilTheUserTurnsOffBackgroundPlayback() {
        val key = "video_background_playback"
        val saved = PlayerKv.get<Boolean>(key)
        try {
            PlayerKv.delete(key)
            assertTrue(VideoBackgroundPlayback.enabled)
            VideoBackgroundPlayback.enabled = false
            assertFalse(VideoBackgroundPlayback.enabled)
            assertFalse(PlayerKv.get(key, true))
            VideoBackgroundPlayback.enabled = true
            assertTrue(PlayerKv.get(key, false))
        } finally {
            if (saved == null) PlayerKv.delete(key) else check(PlayerKv.put(key, saved))
        }
    }
}
