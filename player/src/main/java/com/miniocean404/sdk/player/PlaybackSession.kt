package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.model.PlaybackMedia

public class PlaybackSession(
    vod: PlaybackMedia,
    sourceKey: String?,
    userPickedLine: Boolean,
) {
    private var vod: PlaybackMedia = vod

    private val sourceKey: String = sourceKey ?: ""

    private val userPickedLine: Boolean = userPickedLine

    internal fun vod(): PlaybackMedia = vod

    internal fun adoptVod(value: PlaybackMedia) {
        vod = value
    }

    internal fun sourceKey(): String = sourceKey

    public fun userPickedLine(): Boolean = userPickedLine

    public fun vodKey(): String = sourceKey + "|" + vod.id + "|" + vod.playFlag + "|"

    public fun playbackKey(): String =
        vodKey() + vod.playIndex + "|false|" +
            vod.series
                ?.get(vod.playFlag)
                ?.getOrNull(vod.playIndex)
                ?.name
                .orEmpty()
}
