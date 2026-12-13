package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.model.PlaybackMedia

internal data class SystemPlaybackInfo(
    val title: String?,
    val subtitle: String?,
    val artwork: String?,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
)

internal fun PlaybackMedia.systemPlaybackInfo(): SystemPlaybackInfo {
    val episodes = series?.get(playFlag).orEmpty()
    val episode = episodes.getOrNull(playIndex)
    return SystemPlaybackInfo(
        title = name.ifEmpty { "TVBox" },
        subtitle = episode?.name?.takeIf { it.isNotBlank() } ?: playNote,
        artwork = episode?.artwork?.takeIf { it.isNotBlank() } ?: pic,
        hasPrevious = episode != null && playIndex > 0,
        hasNext = episode != null && playIndex < episodes.lastIndex,
    )
}
