package com.miniocean404.sdk.player.ui

import com.miniocean404.sdk.player.model.PlaybackMedia

internal fun filmShareArtwork(media: PlaybackMedia?): List<String> {
    if (media == null) return emptyList()
    val episodes = media.series?.get(media.playFlag).orEmpty()
    return (listOf(episodes.getOrNull(media.playIndex)?.artwork, media.pic) + episodes.map { it.artwork })
        .filterNotNull()
        .filter { it.isNotBlank() }
        .distinct()
}
