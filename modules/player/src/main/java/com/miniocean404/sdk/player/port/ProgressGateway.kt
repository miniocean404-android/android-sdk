package com.miniocean404.sdk.player.port

import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.PlaybackMedia

public interface ProgressGateway {
    public fun ownerOf(media: PlaybackMedia?): String?

    public fun canRecord(progressKey: String?): Boolean

    public fun save(
        owner: String?,
        progressKey: String?,
        positionMs: Long,
        durationMs: Long,
    ): Boolean

    public fun onPlayStart(progressKey: String?)

    public fun clear(
        owner: String?,
        progressKey: String?,
        discard: Boolean = false,
    )

    public fun inherit(
        owner: String?,
        fromKey: String?,
        toKey: String?,
        positionMs: Long,
    )

    public fun isIncognito(): Boolean

    public fun touchHistory(
        sourceKey: String?,
        media: PlaybackMedia?,
    )

    /** 保存当前影片的参数；不能依赖页面存活或下一次进度采样。 */
    public fun savePlayerConfig(
        media: PlaybackMedia,
        config: String,
    )

    public fun lineFlagsInDisplayOrder(media: PlaybackMedia?): List<String>

    public fun lineFlagIndex(
        lineFlags: List<String>?,
        currentFlag: String?,
    ): Int

    public fun sameEpisodeIndex(
        current: MediaEpisode?,
        target: List<MediaEpisode>?,
        fallbackIndex: Int,
    ): Int

    public suspend fun readCache(urlKey: String): Any?

    public suspend fun readCacheHistory(progressKey: String): Any?

    public suspend fun deleteCache(key: String)

    public fun onEpisodeStart(media: PlaybackMedia?)

    public fun onProgress(
        media: PlaybackMedia?,
        positionMs: Int,
        durationMs: Int,
    )

    public fun flushHistory(
        media: PlaybackMedia?,
        positionMs: Int,
        durationMs: Int,
    ): Boolean

    public fun markFinished(media: PlaybackMedia?)
}
