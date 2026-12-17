package com.miniocean404.sdk.player.ui.portrait

import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeGroupTest {
    @Test
    fun episodeRangesAreOneBasedAndStopAtLastEpisode() {
        assertEquals("1-30", episodeGroupLabel(0, 93))
        assertEquals("31-60", episodeGroupLabel(1, 60))
        assertEquals("91-93", episodeGroupLabel(3, 93))
    }
}
