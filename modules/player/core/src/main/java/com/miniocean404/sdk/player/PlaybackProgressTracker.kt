package com.miniocean404.sdk.player

import android.text.TextUtils
import com.miniocean404.sdk.player.PlaybackAttemptState
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.model.PlaybackMedia
import org.json.JSONObject

public fun introSkipMillis(cfg: JSONObject?): Long =
    if (cfg == null ||
        !cfg.optBoolean("skipMarks", true)
    ) {
        0L
    } else {
        cfg.optInt("st", 0) * 1000L
    }

internal class PlaybackProgressTracker(
    private val host: Host,
) {
    internal interface Host {
        fun playerCfg(): JSONObject?

        fun vod(): PlaybackMedia?

        fun currentSession(): PlaybackSession?

        fun attemptState(): PlaybackAttemptState

        fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState)
    }

    private var progressKey: String? = null

    private var progressOwner: String? = null

    private var inheritProgressKey: String? = null
    private var inheritProgress: Long = 0

    private var startedPlaybackKey: String? = null

    private var startedProgressKey: String? = null

    suspend fun getSavedProgress(url: String?): Long {
        val skip = introSkipMillis(host.playerCfg())
        if (PlayerGateways.progress().isIncognito()) return skip
        val theCache = PlayerGateways.progress().readCache(url ?: return skip)
        if (theCache == null) {
            return skip
        }
        var rec = 0L
        if (theCache is Long) {
            rec = theCache
        } else if (theCache is String) {
            try {
                rec = theCache.toLong()
            } catch (e: NumberFormatException) {
                PlayerLog.i("echo-String value is not a valid long.")
            }
        } else {
            PlayerLog.i("echo-Value cannot be converted to long.")
        }
        return Math.max(rec, skip)
    }

    fun inheritProgressFrom(
        key: String?,
        position: Long,
    ) {
        inheritProgressKey = key
        inheritProgress = position
    }

    fun inheritProgressIfNeeded() {
        try {
            PlayerGateways.progress().inherit(progressOwner, inheritProgressKey, progressKey, inheritProgress)
        } finally {
            inheritProgressKey = null
            inheritProgress = 0
        }
    }

    fun clearInheritProgress() {
        inheritProgressKey = null
        inheritProgress = 0
    }

    fun progressOwner(): String? = progressOwner

    fun progressKey(): String? = progressKey

    fun setProgressKey(progressKey: String?) {
        this.progressKey = progressKey
        this.progressOwner = PlayerGateways.progress().ownerOf(host.vod())
    }

    fun markContentStarted() {
        startedPlaybackKey = host.currentSession()?.playbackKey()
        startedProgressKey = progressKey
    }

    fun clearStartedContent() {
        startedPlaybackKey = null
        startedProgressKey = null
    }

    fun clearStartedPlaybackKey() {
        startedPlaybackKey = null
    }

    fun startedPlaybackKey(): String? = startedPlaybackKey

    fun startedProgressKey(): String? = startedProgressKey

    fun isSameStartedContent(): Boolean = startedProgressKey != null && TextUtils.equals(startedProgressKey, progressKey)

    fun setPendingInherit(
        key: String?,
        progress: Long,
    ) {
        host.updateAttemptState { it.copy(pendingInheritKey = key, pendingInheritProgress = progress) }
    }
}
