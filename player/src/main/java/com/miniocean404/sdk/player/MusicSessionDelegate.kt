package com.miniocean404.sdk.player

import android.text.TextUtils
import com.miniocean404.sdk.player.ExoPlayer
import com.miniocean404.sdk.player.PlaybackAttemptState
import com.miniocean404.sdk.player.PlaybackTimeouts
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.TrackInfo
import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.state.AudioOnlyRules
import com.miniocean404.sdk.player.state.AudioOnlyState
import com.miniocean404.sdk.player.state.PlayState
import org.json.JSONArray
import org.json.JSONObject
import java.util.HashMap

internal class MusicSessionDelegate(
    private val host: Host,
) {
    internal interface Host {
        fun view(): PlaybackViewBridge?

        fun attemptState(): PlaybackAttemptState

        fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState)

        fun timeouts(): PlaybackTimeouts

        fun vod(): PlaybackMedia?

        fun currentSeries(
            flag: String?,
            index: Int,
        ): MediaEpisode?

        fun quality(): JSONObject?

        fun isStartedPlayState(state: PlayState): Boolean

        fun retryAfterStartedError(): Boolean

        fun initParse(
            flag: String?,
            useParse: Boolean,
            playUrl: String,
            url: String,
        )

        fun playUrl(
            url: String,
            headers: HashMap<String, String>?,
        )
    }

    private var audioOnlyIntent = false

    private var audioOnlyConfirmed = false

    private var audioSessionActive = false

    private val trackAudioOnly: () -> Boolean? = { isAudioOnlyPlayback() }

    private var playArtwork: String? = null

    private var playDanmu: String? = null

    private var currentArtwork: String? = null

    fun clearArtworks() {
        playArtwork = null
        currentArtwork = null
    }

    fun beginSwitchPlayback() {
        host.updateAttemptState { it.copy(switchingPlayback = true) }
        host.timeouts().cancelPendingCompletionDrop()
    }

    fun playArtwork(): String? = playArtwork

    fun currentArtwork(): String? = currentArtwork

    fun setCurrentArtwork(artwork: String?) {
        currentArtwork = artwork
    }

    fun playDanmu(): String? = playDanmu

    fun setPlayDanmu(danmu: String?) {
        playDanmu = danmu ?: ""
    }

    fun stopMusicSessionForFailedPlayback() {
        host.updateAttemptState { it.clearSessionFlags() }
        resetAudioSession()
        host.timeouts().cancelPendingCompletionDrop()
        stopMusicSession()
    }

    fun onNewContent() {
        audioOnlyConfirmed = false
    }

    fun onNewPlayStarted() {
        audioOnlyConfirmed = false
        audioSessionActive = false
    }

    fun resetAudioSession() {
        audioSessionActive = false
    }

    fun audioOnlyState(): AudioOnlyState = AudioOnlyRules.state(audioOnlyIntent, audioOnlyConfirmed, trackAudioOnly)

    fun stopMusicSession() {
        audioSessionActive = false
        val view = host.view() ?: return
        PlaybackService.stopSession(view.context(), view.playbackHost())
    }

    fun isConfirmedAudioOnly(): Boolean = audioOnlyState() == AudioOnlyState.CONFIRMED

    fun isAudioOnlyContent(): Boolean = java.lang.Boolean.TRUE == isAudioOnlyPlayback()

    fun setMusicAudioOnly(enabled: Boolean) {
        if (audioOnlyIntent == enabled) return
        audioOnlyIntent = enabled
        PlayerLog.i("echo-music audio-only forced=$enabled")
    }

    fun handlePlayStateForMusicSession(playState: PlayState): Boolean {
        if (host.attemptState().switchingPlayback) {
            if (playState == PlayState.COMPLETED) {
                PlayerLog.i("echo-music keep session while resolving next episode")
                return true
            } else if (playState == PlayState.ERROR) {
                host.updateAttemptState { it.copy(switchingPlayback = false) }
            } else if (host.isStartedPlayState(playState)) {
                if (playState == PlayState.PLAYING || hasPlayableAudio() || audioSessionActive) {
                    host.updateAttemptState { it.copy(switchingPlayback = false) }
                    audioSessionActive = true
                }
            }
        }
        if (!host.attemptState().switchingPlayback) {
            if (playState == PlayState.COMPLETED) {
                host.timeouts().cancelPendingCompletionDrop()
                host.timeouts().armPendingCompletionDrop()
                return false
            }
            updateMusicSession()
        }
        return false
    }

    fun handlePendingCompletionDrop() {
        val st = host.attemptState()
        if (st.switchingPlayback) {
            PlayerLog.i("echo-music completion drop skipped: page registered switching")
            return
        }
        val view = host.view() ?: return
        if (!PlaybackService.isSupported(view.context())) return
        val state = view.playState()
        if (host.isStartedPlayState(state)) {
            PlayerLog.i("echo-music completion drop skipped: kernel already started, state=$state")
            return
        }
        if (!view.isPageAlive()) {
            PlayerLog.i("echo-music completion drop skipped: page not alive, state=$state")
            return
        }
        if (state != PlayState.COMPLETED) {
            PlayerLog.i("echo-music completion drop skipped: state moved on, state=$state")
            return
        }
        PlayerLog.i("echo-music session drop after completed (deferred): no next episode registered")
        PlaybackService.stopSession(view.context(), view.playbackHost())
        audioSessionActive = false
    }

    private fun hasPlayableAudio(): Boolean {
        val trackInfo = currentTrackInfo()
        return trackInfo != null && trackInfo.getAudio().isNotEmpty()
    }

    private fun isAudioOnlyPlayback(): Boolean? {
        val trackInfo = currentTrackInfo()
        if (trackInfo == null || trackInfo.getAudio().isEmpty()) return null
        return trackInfo.getVideo().isEmpty()
    }

    private fun currentTrackInfo(): TrackInfo? {
        val view = host.view() ?: return null
        try {
            val mediaPlayer = view.mediaPlayer()
            if (mediaPlayer is ExoPlayer) {
                return mediaPlayer.getTrackInfo()
            }
        } catch (ignored: Throwable) {
            PlayerLog.d("PlaybackController", "track info unavailable")
        }
        return null
    }

    fun ensureAudioOnlyRender() {
        val view = host.view() ?: return
        val audioOnly = isAudioOnlyPlayback()
        if (java.lang.Boolean.TRUE == audioOnly) {
            view.switchRenderToTexture()
        } else if (java.lang.Boolean.FALSE == audioOnly) {
            view.ensureRenderViewMatchesConfig()
        }
    }

    fun updateMusicSession() {
        val view = host.view() ?: return
        if (!view.isPageAlive()) return
        val context = view.context()
        if (!PlaybackService.isSupported(context)) return
        val st = host.attemptState()
        if (st.switchingPlayback) return
        val vod = host.vod()
        val trackInfo = currentTrackInfo()
        val hasAudio: Boolean? = trackInfo != null && trackInfo.getAudio().isNotEmpty()
        val audioOnly: Boolean? =
            if (audioOnlyIntent && java.lang.Boolean.TRUE == hasAudio) {
                true
            } else if (trackInfo == null || trackInfo.getAudio().isEmpty()) {
                null
            } else {
                trackInfo.getVideo().isEmpty()
            }
        val state = view.playState()
        if (state == PlayState.PLAYING || (host.isStartedPlayState(state) && hasAudio == true)) {
            audioSessionActive = true
        }
        if (audioOnly == true) audioOnlyConfirmed = true
        PlayerLog.i(
            "echo-music session gate: state=" + state + " playing=" + view.isPlaying() +
                " hasAudio=" + hasAudio + " audioOnly=" + audioOnly + " audioPlayback=" + audioSessionActive +
                " audioOnlyConfirmed=" + audioOnlyConfirmed + " audioOnlyState=" + audioOnlyState() +
                " switching=" + st.switchingPlayback +
                " pos=" + view.currentPosition(),
        )
        if (audioSessionActive && java.lang.Boolean.TRUE == audioOnly &&
            !host.isStartedPlayState(state) &&
            TextUtils.isEmpty(playArtwork) && vod != null && !TextUtils.isEmpty(vod.pic)
        ) {
            val artwork = requireNotNull(vod.pic)
            playArtwork = artwork
            view.setArtwork(artwork)
        }
        if ((state == PlayState.ERROR && audioOnlyConfirmed) && host.retryAfterStartedError()) {
            PlayerLog.i("echo-music session keep: auto retry after started error (audio-only)")
            return
        }
        if (vod == null || !audioSessionActive ||
            !state.isInPlaybackState
        ) {
            PlayerLog.i(
                "echo-music session drop: vod=" + (vod != null) + " audioPlayback=" + audioSessionActive +
                    " state=" + state + " (ERROR=" + PlayState.ERROR +
                    " COMPLETED=" + PlayState.COMPLETED + ")",
            )
            PlaybackService.stopSession(context, view.playbackHost())
            audioSessionActive = false
            return
        }
        PlaybackService.updateSession(
            context,
            view.playbackHost(),
            vod.systemPlaybackInfo(),
            view.currentPosition(),
            view.duration(),
            view.isPlaying(),
        )
    }

    fun selectQuality(position: Int): Boolean {
        val quality = host.quality() ?: return false
        return try {
            val urls = JSONArray(quality.optString("url"))
            val url = urls.optString(position * 2 + 1)
            if (TextUtils.isEmpty(url)) return false
            val playUrl = quality.optString("playUrl", "")
            val flag = quality.optString("flag")
            val parse = quality.optString("parse", "1") == "1"
            val jx = quality.optString("jx", "0") == "1"
            val headers = PlaybackController.extractHeaders(quality)
            if (parse || jx) {
                val flags = PlayerGateways.source().vipParseFlags() ?: mutableListOf()
                val userJxList = (playUrl.isEmpty() && flags.contains(flag)) || jx
                host.initParse(flag, userJxList, playUrl, url)
            } else {
                host.view()?.showParse(false)
                host.playUrl(playUrl + url, headers)
            }
            true
        } catch (th: Throwable) {
            false
        }
    }
}
