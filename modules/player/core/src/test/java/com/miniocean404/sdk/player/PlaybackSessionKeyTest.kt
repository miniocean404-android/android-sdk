package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.PlaybackMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PlaybackSessionKeyTest {
    @Test
    fun episodeNameAndLineDistinguishContentWhileSeriesPrefixSurvivesEpisodeSwitch() {
        val media =
            PlaybackMedia(
                "film",
                "影片",
                null,
                "line",
                0,
                "source",
                mapOf(
                    "line" to
                        listOf(
                            MediaEpisode("第1集", "https://media.example/1.mp4"),
                            MediaEpisode("第2集", "https://media.example/2.mp4"),
                        ),
                ),
                "",
                "",
            )
        val first = PlaybackSession(media, "source", true)
        val second = PlaybackSession(media.copy(playIndex = 1), "source", true)
        assertEquals(first.vodKey(), second.vodKey())
        assertNotEquals(first.playbackKey(), second.playbackKey())

        val replaced = media.copy(series = mapOf("line" to listOf(MediaEpisode("新第1集", "https://media.example/new.mp4"))))
        assertNotEquals(first.playbackKey(), PlaybackSession(replaced, "source", true).playbackKey())
        assertNotEquals(first.vodKey(), PlaybackSession(media.copy(playFlag = "other"), "source", true).vodKey())
    }
}
