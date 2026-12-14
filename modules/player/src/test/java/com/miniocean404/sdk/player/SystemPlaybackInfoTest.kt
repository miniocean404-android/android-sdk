package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.PlaybackMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemPlaybackInfoTest {
    @Test
    fun systemControlsDescribeOnlyTheSelectedEpisodeAndItsAvailableNeighbours() {
        val first = MediaEpisode("第一集", "file:///one.mp4", "file:///one.jpg", null, null)
        val last = MediaEpisode("第二集", "file:///two.mp4")
        val media =
            PlaybackMedia(
                "film",
                "片名",
                "file:///poster.jpg",
                "line",
                0,
                "site",
                mapOf("line" to listOf(first, last)),
            )

        val one = media.systemPlaybackInfo()
        assertEquals("片名", one.title)
        assertEquals("第一集", one.subtitle)
        assertEquals("file:///one.jpg", one.artwork)
        assertFalse(one.hasPrevious)
        assertTrue(one.hasNext)

        val two = media.copy(playIndex = 1).systemPlaybackInfo()
        assertEquals("第二集", two.subtitle)
        assertEquals("file:///poster.jpg", two.artwork)
        assertTrue(two.hasPrevious)
        assertFalse(two.hasNext)
    }
}
