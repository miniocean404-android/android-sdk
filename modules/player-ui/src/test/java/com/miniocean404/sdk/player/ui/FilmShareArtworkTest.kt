package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.PlaybackMedia
import org.junit.Assert.assertEquals
import org.junit.Test

class FilmShareArtworkTest {
    @Test
    fun filmOffersCurrentStillAndPosterOnceWithoutEmptyArtwork() {
        val episodes =
            listOf(
                MediaEpisode("One", null, "poster", null, null),
                MediaEpisode("Two", null, "current-still", null, null),
                MediaEpisode("Three", null, "  ", null, null),
            )
        val film = PlaybackMedia("id", "Film", "poster", "series", 1, null, mapOf("series" to episodes))
        assertEquals(listOf("current-still", "poster"), filmShareArtwork(film))
    }
}
