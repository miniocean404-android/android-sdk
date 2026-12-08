package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.model.MediaEpisode
import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeMatcherTest {
    @Test
    fun extractEpisodeNumberKeepsEmptyAndNoEpisodeContract() {
        assertEquals(-1, EpisodeMatcher.extractEpisodeNumber(null))
        assertEquals(-1, EpisodeMatcher.extractEpisodeNumber(""))
        assertEquals(-1, EpisodeMatcher.extractEpisodeNumber("Show 2024 1080p"))
    }

    @Test
    fun extractEpisodeNumberIgnoresYearsAndCodecTags() {
        assertEquals(5, EpisodeMatcher.extractEpisodeNumber("Show 2024 E05 1080p x265"))
        assertEquals(7, EpisodeMatcher.extractEpisodeNumber("[Group] Show - 07 [1080p]"))
        assertEquals(12, EpisodeMatcher.extractEpisodeNumber("Show 第 12 集"))
    }

    @Test
    fun sameEpisodeIndexKeepsFirstHighestScore() {
        val episodes =
            listOf(
                MediaEpisode("第 02 集", null),
                MediaEpisode("第 02 集", null),
            )
        assertEquals(0, EpisodeMatcher.sameEpisodeIndex(MediaEpisode("第 02 集", null), episodes, 1))
    }

    @Test
    fun sameEpisodeIndexClampsFallbackToTargetBounds() {
        val episodes =
            listOf(
                MediaEpisode("第一集", null),
                MediaEpisode("第二集", null),
                MediaEpisode("第三集", null),
            )
        assertEquals(0, EpisodeMatcher.sameEpisodeIndex(null, episodes, -5))
        assertEquals(2, EpisodeMatcher.sameEpisodeIndex(null, episodes, 99))
        assertEquals(0, EpisodeMatcher.sameEpisodeIndex(null, emptyList(), 99))
    }
}
