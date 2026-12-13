package com.miniocean404.sdk.player

import android.os.Looper
import android.text.TextUtils
import com.miniocean404.sdk.player.ExoPlayer
import com.miniocean404.sdk.player.KernelDecision
import com.miniocean404.sdk.player.KernelReusePolicy
import com.miniocean404.sdk.player.MyVideoView
import com.miniocean404.sdk.player.PlaybackAttemptState
import com.miniocean404.sdk.player.PlaybackTimeouts
import com.miniocean404.sdk.player.PlayerEnv
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.PlayerText
import com.miniocean404.sdk.player.R
import com.miniocean404.sdk.player.SlowOpenSignal
import com.miniocean404.sdk.player.VideoCodecInfo
import com.miniocean404.sdk.player.engine.SourcePolicy
import com.miniocean404.sdk.player.engine.iso.IsoSessionSignal
import com.miniocean404.sdk.player.engine.iso.headerValue
import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.ParseOption
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.model.SourceInfo
import com.miniocean404.sdk.player.port.PlayFetcher
import com.miniocean404.sdk.player.state.NearEndRules
import com.miniocean404.sdk.player.state.PlayState
import com.miniocean404.sdk.player.usecase.M3u8PurifyUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.HashMap
import java.util.Locale

public class PlaybackController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val repeatSelection = MutableStateFlow(EpisodeRepeat.Off)
    public val episodeRepeat: StateFlow<EpisodeRepeat> = repeatSelection.asStateFlow()

    public fun selectRepeat(mode: EpisodeRepeat) {
        repeatSelection.value = mode
    }

    private var stoppedByTimer = false

    public val sleepTimer: PlaybackSleepTimer =
        PlaybackSleepTimer(scope, android.os.SystemClock::elapsedRealtime) {
            stoppedByTimer = true
            cancelInFlight()
            timeouts.cancelPendingCompletionDrop()
            view?.playbackHost()?.stopFromMediaSession()
        }

    public fun expireSleepTimerIfDue(): Boolean = sleepTimer.stopIfDue()

    internal fun onPlayingAfterSleepTimer() {
        stoppedByTimer = false
    }

    private var vod: PlaybackMedia? = null

    @Volatile
    private var playerCfg: JSONObject? = null
    private var sourceKey: String = ""
    private var source: SourceInfo? = null

    public data class PlaybackSelection(
        val flag: String?,
        val index: Int,
    )

    private val _selection = MutableStateFlow(PlaybackSelection(null, 0))

    public val selection: StateFlow<PlaybackSelection> = _selection.asStateFlow()

    private val _quality = MutableStateFlow<JSONObject?>(null)

    public val quality: StateFlow<JSONObject?> = _quality.asStateFlow()

    private val mutablePersistedPlayerCfg = MutableStateFlow<String?>(null)

    internal val persistedPlayerCfg: StateFlow<String?> = mutablePersistedPlayerCfg.asStateFlow()

    private val progress: PlaybackProgressTracker =
        PlaybackProgressTracker(
            object : PlaybackProgressTracker.Host {
                override fun playerCfg(): JSONObject? = this@PlaybackController.playerCfg

                override fun vod(): PlaybackMedia? = this@PlaybackController.vod

                override fun currentSession(): PlaybackSession? = this@PlaybackController.currentSession

                override fun attemptState(): PlaybackAttemptState = st

                override fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState) {
                    this@PlaybackController.updateAttemptState(block)
                }
            },
        )

    private var subtitleCacheKey: String? = null
    private var playSubtitle: String? = null
    private var playLyric: String? = null
    private var lyricCacheKey: String? = null

    private var qualityResult: JSONObject? = null

    private var m3u8ProxyUrl: String? = null
    private var m3u8SourceUrl: String? = null

    internal fun startSession(session: PlaybackSession) {
        cancelInFlight()
        timeouts.cancelPendingCompletionDrop()
        resolver.resetGen()
        val previousSession = currentSession
        val contentChanged =
            previousSession == null ||
                !TextUtils.equals(previousSession.playbackKey(), session.playbackKey())
        sleepTimer.onMediaChanged(previousSession?.vod(), session.vod())
        if (contentChanged) {
            music.clearArtworks()
        }
        // 纯音频确认必须绑定当前内容：否则「先播纯音频、再播带视频轨的内容」时这个标记会残留，
        // 使视频内容被 isConfirmedAudioOnly() 误判为音频并自动跳进音乐页。
        music.onNewContent()
        currentSession = session
        if (contentChanged) {
            progress.clearStartedPlaybackKey()
        }
        if (st.castAborted) PlayerLog.i("echo-cast abort clear: new playback session")
        st = st.beginSession()
        clearM3u8ProxyUrl()
        vod = session.vod()
        _selection.value = PlaybackSelection(vod?.playFlag, vod?.playIndex ?: 0)
        qualityResult = null
        _quality.value = null
        sourceKey = session.sourceKey()
        source = PlayerGateways.source().source(sourceKey)
        PlayerGateways.source().saveCurrentSourceKey(sourceKey)
        initPlayerCfg()
        mutablePersistedPlayerCfg.value = vod?.playerCfg
    }

    internal fun initPlayerCfg() {
        config.initPlayerCfg()
    }

    internal fun updateSelection(
        flag: String?,
        index: Int,
    ) {
        val current = vod ?: return
        if (current.playFlag != flag || current.playIndex != index) retry.restoreAutoSwitchedDecode()
        val updated =
            current.copy(
                playFlag = flag,
                playIndex = index,
                playNote =
                    current.series
                        ?.get(flag)
                        ?.getOrNull(index)
                        ?.name ?: "",
            )
        sleepTimer.onMediaChanged(current, updated)
        vod = updated
        currentSession?.adoptVod(updated)
        view?.onSessionVodUpdated(updated)
        _selection.value = PlaybackSelection(flag, index)
    }

    private fun publishPersistedPlayerCfg(cfg: String) {
        val updated = vod?.copy(playerCfg = cfg)
        if (updated != null) {
            PlayerGateways.progress().savePlayerConfig(updated, cfg)
            vod = updated
            currentSession?.adoptVod(updated)
            view?.onSessionVodUpdated(updated)
        }
        mutablePersistedPlayerCfg.value = cfg
    }

    public fun updatePlayerCfg(
        mutate: (JSONObject) -> Unit,
        suppressAutoSwitch: Boolean = false,
        suppressDecodeFallback: Boolean = false,
    ) {
        commitPlayerCfg(mutate, true, suppressAutoSwitch, suppressDecodeFallback)
    }

    internal fun commitPlayerCfg(
        mutate: (JSONObject) -> Unit,
        persist: Boolean,
        suppressAutoSwitch: Boolean = false,
        suppressDecodeFallback: Boolean = false,
    ): Boolean {
        if (suppressAutoSwitch) config.setAllowSwitchPlayer(false)
        if (suppressDecodeFallback) config.setAllowDecodeFallback(false)
        val current = playerCfg ?: return false
        val next =
            try {
                JSONObject(current.toString())
            } catch (th: Throwable) {
                PlayerLog.e("PlaybackController", th)
                return false
            }
        try {
            mutate(next)
        } catch (th: Throwable) {
            PlayerLog.e("PlaybackController", th)
            return false
        }
        playerCfg = next
        val bridge = view
        if (bridge != null) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                bridge.applyPlayerConfig(next)
            } else {
                bridge.runOnUi {
                    val latest = playerCfg
                    if (latest != null) bridge.applyPlayerConfig(latest)
                }
            }
        }
        if (persist) {
            val persisted = (config.playerCfgForPersist() ?: next).toString()
            publishPersistedPlayerCfg(persisted)
        }
        return true
    }

    public suspend fun getSavedProgress(url: String?): Long = progress.getSavedProgress(url)

    public fun inheritProgressFrom(
        key: String?,
        position: Long,
    ) {
        progress.inheritProgressFrom(key, position)
    }

    internal fun inheritProgressIfNeeded() {
        progress.inheritProgressIfNeeded()
    }

    internal fun migrateProgressOnLineSwitch() {
        val started = progress.startedProgressKey()
        val key = progressKey()
        val userPicked = st.userPickedLine
        val live = view?.currentPosition() ?: 0L
        if (live > 0 || started.isNullOrEmpty()) {
            migrateProgressOnLineSwitchNow(userPicked, started, key, if (live > 0) live else 0L)
            return
        }
        scope.launch {
            migrateProgressOnLineSwitchNow(userPicked, started, key, getSavedProgress(started))
        }
    }

    private fun migrateProgressOnLineSwitchNow(
        userPicked: Boolean,
        started: String?,
        key: String?,
        position: Long,
    ) {
        if (!ProgressSampling.lineSwitchMigrate(userPicked, started, key, position)) return
        val duration = view?.duration() ?: 0L
        PlayerGateways.progress().save(progressOwner(), key, position, duration)
        PlayerLog.i("echo-switchLine migrate pos=" + position + " dur=" + duration + " key=" + key)
    }

    public fun progressOwner(): String? = progress.progressOwner()

    public fun currentSeries(
        flag: String?,
        index: Int,
    ): MediaEpisode? {
        val currentVod = vod ?: return null
        val seriesMap = currentVod.series ?: return null
        if (flag == null) return null
        val currentList = seriesMap[flag] ?: return null
        if (currentList.isEmpty()) return null
        val safeIndex = Math.max(0, Math.min(index, currentList.size - 1))
        return currentList[safeIndex]
    }

    internal fun isStalePlayResult(info: JSONObject): Boolean {
        val currentVod = vod
        if (currentVod == null || currentVod.series == null || TextUtils.isEmpty(progress.progressKey())) return false
        val resultKey = info.optString("proKey", "")
        if (!TextUtils.isEmpty(resultKey) && progress.progressKey() != resultKey) return true
        val resultFlag = info.optString("flag", "")
        if (!TextUtils.isEmpty(resultFlag) && resultFlag != currentVod.playFlag) return true
        val sourceUrl = info.optString("key", "")
        if (!TextUtils.isEmpty(sourceUrl)) {
            val vs = currentSeries(currentVod.playFlag, currentVod.playIndex)
            return vs != null && sourceUrl != vs.url
        }
        return false
    }

    internal fun publishQuality(info: JSONObject?) {
        try {
            val src = info ?: throw JSONException("invalid quality urls")
            val urls = JSONArray(src.optString("url"))
            if (urls.length() < 4 || urls.length() % 2 != 0) throw JSONException("invalid quality urls")
            qualityResult = JSONObject(src.toString())
            _quality.value = qualityResult
        } catch (th: Throwable) {
            qualityResult = null
            _quality.value = null
        }
    }

    public fun quality(): JSONObject? = qualityResult

    public fun getCastUrl(url: String?): String? {
        if (url == null || url.isEmpty()) return url
        if (isM3u8ProxyUrl(url) && !TextUtils.isEmpty(m3u8SourceUrl)) return m3u8SourceUrl
        val local = PlayerGateways.source().localProxyAddress(true)
        if (!TextUtils.isEmpty(local) && url.startsWith(local)) {
            val server = PlayerGateways.source().localProxyAddress(false)
            return server + url.substring(local.length)
        }
        return url
    }

    public fun isM3u8ProxyUrl(url: String?): Boolean = !TextUtils.isEmpty(m3u8ProxyUrl) && url == m3u8ProxyUrl

    public fun onM3u8ProxyResolved(
        proxyUrl: String?,
        sourceUrl: String?,
    ) {
        m3u8ProxyUrl = proxyUrl
        m3u8SourceUrl = sourceUrl
    }

    public fun m3u8SourceUrl(): String? = m3u8SourceUrl

    public fun clearM3u8ProxyUrl() {
        m3u8ProxyUrl = null
        m3u8SourceUrl = null
    }

    public fun vod(): PlaybackMedia? = vod

    public fun playerCfg(): JSONObject? = playerCfg

    public fun source(): SourceInfo? = source

    public fun sourceKey(): String = sourceKey

    public fun progressKey(): String? = progress.progressKey()

    internal fun setProgressKey(progressKey: String?) {
        progress.setProgressKey(progressKey)
    }

    public fun subtitleCacheKey(): String? = subtitleCacheKey

    internal fun setSubtitleCacheKey(subtitleCacheKey: String?) {
        this.subtitleCacheKey = subtitleCacheKey
    }

    public fun playSubtitle(): String? = playSubtitle

    internal fun setPlaySubtitle(playSubtitle: String?) {
        this.playSubtitle = playSubtitle
    }

    public fun playLyric(): String? = playLyric

    internal fun setPlayLyric(playLyric: String?) {
        this.playLyric = playLyric
    }

    public fun lyricCacheKey(): String? = lyricCacheKey

    internal fun setLyricCacheKey(lyricCacheKey: String?) {
        this.lyricCacheKey = lyricCacheKey
    }

    @Volatile
    private var view: PlaybackViewBridge? = null

    public fun attachViewBridge(bridge: PlaybackViewBridge) {
        this.view = bridge
    }

    private val timeouts: PlaybackTimeouts =
        PlaybackTimeouts(
            object : PlaybackTimeouts.Callback {
                override fun onResolvePlayUrlTimeout() {
                    handleResolvePlayUrlTimeout()
                }

                override fun onSwitchLinePlayTimeout() {
                    handleSwitchLinePlayTimeout()
                }

                override fun onPendingCompletionDrop() {
                    music.handlePendingCompletionDrop()
                }
            },
        )

    private val config: PlaybackConfigDelegate =
        PlaybackConfigDelegate(
            object : PlaybackConfigDelegate.Host {
                override fun vod(): PlaybackMedia? = this@PlaybackController.vod

                override fun source(): SourceInfo? = this@PlaybackController.source

                override fun playerCfg(): JSONObject? = this@PlaybackController.playerCfg

                override fun setPlayerCfg(cfg: JSONObject) {
                    this@PlaybackController.playerCfg = cfg
                }

                override fun commitPlayerCfg(
                    mutate: (JSONObject) -> Unit,
                    persist: Boolean,
                ): Boolean = this@PlaybackController.commitPlayerCfg(mutate, persist)

                override fun attemptState(): PlaybackAttemptState = st

                override fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState) {
                    this@PlaybackController.updateAttemptState(block)
                }
            },
        )

    private val retry: PlaybackRetryDelegate =
        PlaybackRetryDelegate(
            object : PlaybackRetryDelegate.Host {
                override fun attemptState(): PlaybackAttemptState = st

                override fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState) {
                    this@PlaybackController.updateAttemptState(block)
                }

                override fun view(): PlaybackViewBridge? = this@PlaybackController.view

                override fun playerCfg(): JSONObject? = this@PlaybackController.playerCfg

                override fun commitPlayerCfg(
                    mutate: (JSONObject) -> Unit,
                    persist: Boolean,
                ): Boolean = this@PlaybackController.commitPlayerCfg(mutate, persist)

                override fun vod(): PlaybackMedia? = this@PlaybackController.vod

                override fun updateSelection(
                    flag: String?,
                    index: Int,
                ) = this@PlaybackController.updateSelection(flag, index)

                override fun source(): SourceInfo? = this@PlaybackController.source()

                override fun currentSeries(
                    flag: String?,
                    index: Int,
                ): MediaEpisode? = this@PlaybackController.currentSeries(flag, index)

                override fun progressKey(): String? = this@PlaybackController.progressKey()

                override suspend fun getSavedProgress(url: String): Long = this@PlaybackController.getSavedProgress(url)

                override fun inheritProgressFrom(
                    key: String?,
                    position: Long,
                ) {
                    this@PlaybackController.inheritProgressFrom(key, position)
                }

                override fun videoCodecInfo(): VideoCodecInfo = this@PlaybackController.view?.videoCodecInfo() ?: VideoCodecInfo()

                override fun webPlayUrl(): String? = resolvedPlayUrl.value

                override fun webHeaderMap(): HashMap<String, String>? = this@PlaybackController.webHeaderMap

                override fun resolverHasFoundUrls(): Boolean = resolver.hasFoundUrls()

                override fun resolverConsumeFoundUrl() {
                    resolver.consumeFoundUrl()
                }

                override fun play(reset: Boolean) {
                    this@PlaybackController.play(reset)
                }

                override fun playUrl(
                    url: String,
                    headers: HashMap<String, String>?,
                ) {
                    this@PlaybackController.playUrl(url, headers)
                }

                override fun stopParse() {
                    this@PlaybackController.stopParse()
                }

                override fun initParseLoadFound() {
                    this@PlaybackController.initParseLoadFound()
                }

                override fun cancelPlayRequest() {
                    fetch.cancelPlayRequest()
                }

                override fun cancelPlayTimeout() {
                    this@PlaybackController.cancelPlayTimeout()
                }

                override fun startSwitchLinePlayTimeout(isoSession: Boolean) {
                    this@PlaybackController.startSwitchLinePlayTimeout(isoSession)
                }

                override fun extendSwitchLinePlayTimeout(graceMs: Long) {
                    this@PlaybackController.extendSwitchLinePlayTimeout(graceMs)
                }

                override fun isPlaybackStarted(): Boolean = this@PlaybackController.isPlaybackStarted()

                override fun stopMusicSessionForFailedPlayback() {
                    music.stopMusicSessionForFailedPlayback()
                }

                override fun closeCastPrepare() {
                    this@PlaybackController.closeCastPrepare()
                }

                override fun isCrossContentReuseAllowed(): Boolean = this@PlaybackController.isCrossContentReuseAllowed()
            },
        )

    private val resolver: PlayUrlResolver =
        PlayUrlResolver(
            object : PlayUrlResolver.Host {
                override fun view(): PlaybackViewBridge? = this@PlaybackController.view

                override fun source(): SourceInfo? = this@PlaybackController.source()

                override fun webHeaderMap(): HashMap<String, String>? = this@PlaybackController.webHeaderMap

                override fun setWebHeaderMap(headers: HashMap<String, String>?) {
                    this@PlaybackController.webHeaderMap = headers
                }

                override fun webUserAgent(): String? = this@PlaybackController.webUserAgent

                override fun setWebUserAgent(userAgent: String?) {
                    this@PlaybackController.webUserAgent = userAgent
                }

                override fun playUrl(
                    url: String,
                    headers: HashMap<String, String>?,
                ) {
                    this@PlaybackController.playUrl(url, headers)
                }

                override fun playUrl(
                    gen: Int,
                    url: String,
                    headers: HashMap<String, String>?,
                ) {
                    this@PlaybackController.playUrl(gen, url, headers)
                }

                override fun cancelPlayRequest() {
                    fetch.cancelPlayRequest()
                }

                override fun cancelM3u8Purify() {
                    M3u8PurifyUseCase.cancelActive()
                }
            },
        )

    @Volatile
    private var st: PlaybackAttemptState = PlaybackAttemptState()

    internal fun attemptState(): PlaybackAttemptState = st

    internal fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState) {
        st = block(st)
    }

    public fun beginNewPlay() {
        st = st.beginNewPlay()
        IsoSessionSignal.reset()
        timeouts.cancelPendingCompletionDrop()
        music.onNewPlayStarted()
    }

    private fun <T> probeKernelError(
        fallback: T,
        label: String,
        read: (ExoPlayer) -> T,
    ): T {
        try {
            val live = view?.mediaPlayer()
            if (live is ExoPlayer) return read(live)
        } catch (ignored: Throwable) {
            PlayerLog.d("PlaybackController", label + " probe failed")
        }
        return fallback
    }

    public fun isLastErrorExceedsDecodeCapability(): Boolean =
        probeKernelError(false, "exo decode capability") { it.lastErrorExceedsDecodeCapability() }

    public fun isLastErrorTenBitFormat(): Boolean = probeKernelError(false, "exo bit depth") { it.lastErrorTenBitFormat() }

    internal fun lastErrorHttpStatus(): Int = probeKernelError(0, "exo http status") { it.lastErrorHttpStatus() }

    internal fun rememberErrorHttpStatus() {
        st = st.copy(lastHttpStatus = lastErrorHttpStatus())
    }

    public fun errorHttpStatusForTip(): Int {
        val live = lastErrorHttpStatus()
        return if (live > 0) live else st.lastHttpStatus
    }

    public fun beginCastPrepare() {
        st = st.copy(castPrepareOnly = true)
    }

    public fun isCastPrepareOnly(): Boolean = st.castPrepareOnly

    public fun closeCastPrepare() {
        st = st.abortCastSession()
        resolver.nextGen()
        PlayerLog.i("echo-cast abort set: drop in-flight resolve results")
    }

    public fun clearCastAbort() {
        val cleared = st.clearCastAbort()
        st = cleared.state
        if (cleared.value) PlayerLog.i("echo-cast abort clear")
    }

    internal fun markStoppedForSourceSwitch() {
        st = st.stoppedForSourceSwitch()
    }

    public fun beginSourceSwitch(position: Long) {
        cancelPlayTimeout()
        stopParse()
        markStoppedForSourceSwitch()
        stopMusicSessionForFailedPlayback()
        setPendingInherit(progressKey(), position)
        setWebPlayUrl(null)
        setWebHeaderMap(null)
        initParseLoadFound()
    }

    internal fun consumeReusePlayerOnSwitch(): Boolean {
        val consumed = st.consumeReuseIntent()
        st = consumed.state
        return consumed.value
    }

    public fun setReusePlayerOnSwitch(reuse: Boolean) {
        st = st.setReuseIntent(reuse)
    }

    internal fun setReleasePlayerOnSwitch(release: Boolean) {
        st = st.setReleaseIntent(release)
    }

    public fun clearTriedLines() {
        st = st.linesExhausted()
    }

    internal fun setUserPickedLine(picked: Boolean) {
        st = st.copy(userPickedLine = picked)
    }

    internal fun resetAutoRetryState() {
        st = st.userSelfRescue()
    }

    public fun prepareUserReplay() {
        resetAutoRetryState()
        clearTriedLines()
        setPlaybackStarted(false)
    }

    internal fun setPlaybackStarted(started: Boolean) {
        st = st.copy(playbackStarted = started)
    }

    internal fun setPlayTimeoutBasePosition(position: Long) {
        st = st.copy(playTimeoutBasePosition = position)
    }

    internal fun playTimeoutBasePosition(): Long = st.playTimeoutBasePosition

    internal fun isStartedPlayState(state: PlayState): Boolean =
        state == PlayState.PREPARED || state == PlayState.BUFFERED || state == PlayState.PLAYING

    internal fun markPlaybackStarted() {
        st = st.copy(playbackStarted = true)
        SlowOpenSignal.disarm()
        PlayerGateways.progress().onPlayStart(progressKey())
        cancelPlayTimeout()
    }

    internal fun onKernelPlayStateChanged(playState: PlayState): Boolean {
        if (webPlayUrl() == null || !isStartedPlayState(playState)) return false
        markPlaybackStarted()
        return true
    }

    internal fun onKernelPlayError() {
        rememberErrorHttpStatus()
        if (isPlaybackStarted()) {
            cancelPlayTimeout()
            view?.hideTipOnUiThread()
            if (retryAfterStartedError()) return
            scope.launch {
                if (autoRetry()) return@launch
                stopMusicSessionForFailedPlayback()
                showTerminalError()
            }
            return
        }
        scope.launch {
            if (!autoRetry()) {
                cancelPlayTimeout()
                stopMusicSessionForFailedPlayback()
                showTerminalError()
            }
        }
    }

    private fun showTerminalError() {
        val bridge = view ?: return
        if (!bridge.isPageAlive()) return
        bridge.showTip(terminalErrorText(str(R.string.sdk_player_player_error_play), playbackError = true), false, true)
    }

    internal fun onPlaybackCompleted() {
        if (!st.skipEndPending || stoppedByTimer || sleepTimer.onEpisodeEnd()) return
        st = st.consumeSkipEnd()
        val preProgressKey = progressKey()
        val preOwner = progressOwner()
        clearTriedLines()
        val currentVod = vod()
        val episodes = currentVod?.series?.get(currentVod.playFlag)
        if (currentVod == null || episodes == null || currentVod.playIndex !in episodes.indices) return
        val next = episodeRepeat.value.nextIndex(currentVod.playIndex, episodes.size)
        if (next == null) {
            view?.toast(str(R.string.sdk_player_player_last_episode))
            return
        }
        if (next == currentVod.playIndex) {
            // 同集循环须丢弃片尾的内核续播位置，保留本集字幕和轨道。
            clearStartedContent()
            if (preProgressKey != null) PlayerGateways.progress().clear(preOwner ?: "", preProgressKey)
        }
        updateSelection(currentVod.playFlag, next)
        setUserPickedLine(false)
        setReusePlayerOnSwitch(true)
        play(false)
        if (preProgressKey != null) {
            PlayerGateways.progress().clear(preOwner ?: "", preProgressKey, discard = true)
        }
    }

    public fun playAdjacentEpisode(forward: Boolean) {
        st = st.consumeSkipEnd()
        clearTriedLines()
        val boundaryText = if (forward) R.string.sdk_player_player_last_episode else R.string.sdk_player_player_first_episode
        val currentVod = vod()
        val episodes = currentVod?.series?.get(currentVod.playFlag)
        if (currentVod == null || episodes == null) {
            view?.toast(str(boundaryText))
            return
        }
        val nextIndex = if (forward) currentVod.playIndex + 1 else currentVod.playIndex - 1
        if (nextIndex < 0 || nextIndex >= episodes.size) {
            view?.toast(str(boundaryText))
            return
        }
        updateSelection(currentVod.playFlag, nextIndex)
        setUserPickedLine(false)
        setReusePlayerOnSwitch(true)
        play(false)
    }

    public fun onNearEndProgress(
        positionMs: Long,
        durationMs: Long,
    ) {
        if (!st.skipEndPending) return
        if (playerCfg?.optBoolean("skipMarks", true) == false) return
        val et = playerCfg?.optInt("et", 0) ?: 0
        if (!NearEndRules.shouldAdvance(positionMs, durationMs, et)) return
        onPlaybackCompleted()
    }

    internal fun terminalErrorText(
        err: String,
        playbackError: Boolean,
    ): String {
        val httpStatus = if (playbackError) errorHttpStatusForTip() else 0
        return when {
            isSourceStub() -> {
                str(R.string.sdk_player_player_source_invalid)
            }

            isIsoBandwidthStopped() -> {
                str(R.string.sdk_player_player_iso_bandwidth_low)
            }

            isLastErrorExceedsDecodeCapability() -> {
                str(
                    if (isLastErrorTenBitFormat()) {
                        R.string.sdk_player_player_decode_10bit_tip
                    } else {
                        R.string.sdk_player_player_decode_exceeds_capability
                    },
                )
            }

            httpStatus > 0 -> {
                str(R.string.sdk_player_player_error_play_http, httpStatus)
            }

            else -> {
                err
            }
        }
    }

    public fun isIsoBandwidthStopped(): Boolean = (st.isoSession || IsoSessionSignal.escalated()) && st.isoBandwidthSwitchTried

    public fun isSourceStub(): Boolean = IsoSessionSignal.stubBytes() > 0

    public fun isIsoEscalated(): Boolean = IsoSessionSignal.escalated()

    public fun isPlaybackStarted(): Boolean {
        if (st.playbackStarted) return true
        val bridge = view ?: return false
        return isStartedPlayState(bridge.playState()) || hasPlaybackProgress(bridge.currentPosition()) || bridge.isPlaying()
    }

    private fun hasPlaybackProgress(progress: Long): Boolean = progress > Math.max(st.playTimeoutBasePosition, 0) + 1000

    internal fun startResolvePlayUrlTimeout() {
        timeouts.startResolvePlayUrlTimeout(getResolvePlayUrlTimeoutMs())
    }

    private fun getResolvePlayUrlTimeoutMs(): Long {
        val bean = source() ?: return PlaybackTimeouts.RESOLVE_PLAY_URL_TIMEOUT_MS
        return Math.max(PlaybackTimeouts.RESOLVE_PLAY_URL_TIMEOUT_MS, (bean.playTimeoutSeconds + 1L) * 1000L)
    }

    internal fun startSwitchLinePlayTimeout(isoSession: Boolean) {
        if (!st.allowAutoSwitchLine) {
            cancelPlayTimeout()
            return
        }
        cancelPlayTimeout()
        val timeoutMs = PlaybackTimeouts.switchLinePlayTimeoutMs(isoSession, st.localProxySession)
        PlayerLog.i("echo-switchLinePlay start timeout:$timeoutMs localProxy=${st.localProxySession}")
        timeouts.startSwitchLinePlayTimeout(timeoutMs)
    }

    internal fun extendSwitchLinePlayTimeout(graceMs: Long) {
        if (!st.allowAutoSwitchLine) {
            cancelPlayTimeout()
            return
        }
        cancelPlayTimeout()
        PlayerLog.i("echo-switchLinePlay extend grace:$graceMs")
        timeouts.startSwitchLinePlayTimeout(graceMs)
    }

    internal fun cancelSwitchLinePlayTimeout() {
        cancelPlayTimeout()
    }

    public fun cancelPlayTimeout() {
        timeouts.cancelPlayTimeout()
    }

    internal fun cancelResolvePlayUrlTimeout() {
        timeouts.cancelResolvePlayUrlTimeout()
    }

    public fun retryAfterStartedError(): Boolean = retry.retryAfterStartedError()

    public suspend fun autoRetry(): Boolean = retry.autoRetry()

    internal suspend fun tryNextLineIfEnabled(): Boolean = retry.tryNextLineIfEnabled()

    internal suspend fun tryNextLine(): Boolean = retry.tryNextLine()

    internal fun handleResolvePlayUrlTimeout() {
        scope.launch { retry.handleResolvePlayUrlTimeout() }
    }

    internal fun handleResolvePlayUrlFailed(err: String) {
        scope.launch { retry.handleResolvePlayUrlFailed(err) }
    }

    internal fun handleSwitchLinePlayTimeout() {
        scope.launch { retry.handleSwitchLinePlayTimeout() }
    }

    private val resolvedPlayUrl = MutableStateFlow<String?>(null)

    public val webPlayUrlFlow: StateFlow<String?> = resolvedPlayUrl.asStateFlow()

    private var webHeaderMap: HashMap<String, String>? = null
    private var webUserAgent: String? = null

    private val fetch: PlaybackFetch = PlaybackFetch(this)

    private var currentSession: PlaybackSession? = null

    public fun currentSession(): PlaybackSession? = currentSession

    internal fun clearSession() {
        sleepTimer.select(SleepChoice.Off)
        currentSession = null
    }

    public fun startVideoPlayback(
        view: MyVideoView,
        url: String,
        headers: HashMap<String, String>?,
        forceExoPlayer: Boolean,
        releaseKernel: () -> Unit,
        trackMemoryKey: String,
        renderRebuildGuard: (() -> Boolean)? = null,
        startLineTimeoutIso: Boolean? = null,
    ): Boolean {
        if (renderRebuildGuard != null && view.mediaPlayer != null && renderRebuildGuard() &&
            view.needsRenderRebuild(view.factoryRenderType())
        ) {
            view.requireKernelRebuild()
            PlayerLog.i("echo-render-changed: rebuild kernel on next start")
        }
        if (view.isKernelErrored()) {
            view.requireKernelRebuild()
            PlayerLog.i("echo-kernel-error: rebuild errored kernel on start")
        }
        val rebuildKernel = view.consumeKernelRebuildRequired()
        val kernelPresent = view.mediaPlayer != null
        val reusePlayer =
            KernelReusePolicy.decide(kernelPresent, rebuildKernel, forceExoPlayer, true) == KernelDecision.REUSE
        val sameContent = reusePlayer && isSameStartedContent()
        if (!reusePlayer && kernelPresent) releaseKernel()
        if (sameContent) view.saveCurrentProgress()
        view.setProgressKey(progressKey())
        view.setTrackMemoryKey(trackMemoryKey)
        markContentStarted()
        st = st.copy(skipEndPending = true)
        if (headers != null) {
            view.setUrl(url, headers)
        } else {
            view.setUrl(url)
        }
        if (startLineTimeoutIso != null) startSwitchLinePlayTimeout(startLineTimeoutIso)
        if (reusePlayer) {
            val base = playTimeoutBasePosition()
            view.skipPositionWhenPlay((if (sameContent) view.resumePositionForReplay(base) else base).toInt())
            view.replay(false)
        } else {
            view.start()
        }
        return reusePlayer
    }

    internal fun markContentStarted() {
        progress.markContentStarted()
    }

    public fun onSessionTakenOver(userPickedLine: Boolean) {
        config.syncOnTakeover()
        markContentStarted()
        setUserPickedLine(userPickedLine)
    }

    public fun onNewPlayArmed(
        userPickedLine: Boolean,
        reusePlayerOnSwitch: Boolean,
    ) {
        setUserPickedLine(userPickedLine)
        if (reusePlayerOnSwitch) setReusePlayerOnSwitch(true)
    }

    public fun clearStartedContent() {
        progress.clearStartedContent()
    }

    public fun startedPlaybackKey(): String? = progress.startedPlaybackKey()

    internal fun startedProgressKey(): String? = progress.startedProgressKey()

    internal fun isSameContentRestart(): Boolean {
        val refresh = st.consumeRefreshKeepsProgress()
        st = refresh.state
        return ProgressSampling.restartKeepsProgress(
            st.userPickedLine,
            progress.startedPlaybackKey(),
            currentSession?.playbackKey(),
            refresh.value,
        )
    }

    public fun isSameStartedContent(): Boolean = progress.isSameStartedContent()

    public fun initFetch() {
        fetch.init()
    }

    public fun releaseFetch() {
        fetch.release()
    }

    internal fun viewBridge(): PlaybackViewBridge? = view

    internal fun setCurrentArtwork(artwork: String?) {
        music.setCurrentArtwork(artwork)
    }

    public fun webPlayUrl(): String? = resolvedPlayUrl.value

    internal fun setWebPlayUrl(webPlayUrl: String?) {
        resolvedPlayUrl.value = webPlayUrl
    }

    public fun webHeaderMap(): HashMap<String, String>? = webHeaderMap

    internal fun setWebHeaderMap(webHeaderMap: HashMap<String, String>?) {
        this.webHeaderMap = webHeaderMap
    }

    internal fun webUserAgent(): String? = webUserAgent

    internal fun setWebUserAgent(webUserAgent: String?) {
        this.webUserAgent = webUserAgent
    }

    internal fun initParse(
        flag: String?,
        useParse: Boolean,
        playUrl: String,
        url: String,
    ) {
        resolver.initParse(flag, useParse, playUrl, url)
    }

    public fun requestParse(pb: ParseOption) {
        resetAutoRetryState()
        clearTriedLines()
        doParse(pb)
    }

    internal fun doParse(pb: ParseOption) {
        clearCastAbort()
        resolver.doParse(pb)
    }

    public fun stopParse() {
        resolver.stopParse()
    }

    public fun initParseLoadFound() {
        resolver.initParseLoadFound()
    }

    public fun isParseResultCurrent(gen: Int): Boolean = resolver.isParseResultCurrent(gen)

    internal fun stopLoadWebView(destroy: Boolean) {
        resolver.stopLoadWebView(destroy)
    }

    public fun isSwitchStopPending(): Boolean = st.switchStopPending

    internal fun setPendingInherit(
        key: String?,
        progress: Long,
    ) {
        this.progress.setPendingInherit(key, progress)
    }

    public fun publishTitle() {
        if (view == null) return
        val currentVod = vod() ?: return
        val vs = currentSeries(currentVod.playFlag, currentVod.playIndex) ?: return
        view?.setTitle(currentVod.name + " " + vs.name)
    }

    private val starter: PlaybackStarter =
        PlaybackStarter(
            object : PlaybackStarter.Host {
                override fun attemptState(): PlaybackAttemptState = st

                override fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState) {
                    this@PlaybackController.updateAttemptState(block)
                }

                override fun view(): PlaybackViewBridge? = this@PlaybackController.view

                override fun vod(): PlaybackMedia? = this@PlaybackController.vod

                override fun playerCfg(): JSONObject? = this@PlaybackController.playerCfg

                override fun sourceKey(): String = this@PlaybackController.sourceKey()

                override fun currentSeries(
                    flag: String?,
                    index: Int,
                ): MediaEpisode? = this@PlaybackController.currentSeries(flag, index)

                override fun playSubtitle(): String? = this@PlaybackController.playSubtitle()

                override fun progressKey(): String? = this@PlaybackController.progressKey()

                override fun progressOwner(): String? = this@PlaybackController.progressOwner()

                override fun startedProgressKey(): String? = progress.startedProgressKey()

                override fun isSameContentRestart(): Boolean = this@PlaybackController.isSameContentRestart()

                override fun subtitleCacheKey(): String? = this@PlaybackController.subtitleCacheKey()

                override fun setProgressKey(key: String?) {
                    this@PlaybackController.setProgressKey(key)
                }

                override fun setSubtitleCacheKey(key: String?) {
                    this@PlaybackController.setSubtitleCacheKey(key)
                }

                override suspend fun getSavedProgress(url: String?): Long = this@PlaybackController.getSavedProgress(url)

                override fun inheritProgressFrom(
                    key: String?,
                    position: Long,
                ) {
                    this@PlaybackController.inheritProgressFrom(key, position)
                }

                override fun inheritProgressIfNeeded() {
                    this@PlaybackController.inheritProgressIfNeeded()
                }

                override fun migrateProgressOnLineSwitch() {
                    this@PlaybackController.migrateProgressOnLineSwitch()
                }

                override fun clearInheritProgress() {
                    progress.clearInheritProgress()
                }

                override fun handleResolvePlayUrlFailed(err: String) {
                    this@PlaybackController.handleResolvePlayUrlFailed(err)
                }

                override fun publishTitle() {
                    this@PlaybackController.publishTitle()
                }

                override fun beginNewPlay() {
                    this@PlaybackController.beginNewPlay()
                }

                override fun consumeReusePlayerOnSwitch(): Boolean = this@PlaybackController.consumeReusePlayerOnSwitch()

                override fun stopParse() {
                    this@PlaybackController.stopParse()
                }

                override fun initParseLoadFound() {
                    this@PlaybackController.initParseLoadFound()
                }

                override fun setWebPlayUrl(url: String?) {
                    this@PlaybackController.setWebPlayUrl(url)
                }

                override fun setWebHeaderMap(headers: HashMap<String, String>?) {
                    this@PlaybackController.setWebHeaderMap(headers)
                }

                override fun startResolvePlayUrlTimeout() {
                    this@PlaybackController.startResolvePlayUrlTimeout()
                }

                override fun startSwitchLinePlayTimeout(isoSession: Boolean) {
                    this@PlaybackController.startSwitchLinePlayTimeout(isoSession)
                }

                override fun cancelPlayTimeout() {
                    this@PlaybackController.cancelPlayTimeout()
                }

                override fun closeCastPrepare() {
                    this@PlaybackController.closeCastPrepare()
                }

                override fun setPlayTimeoutBasePosition(position: Long) {
                    this@PlaybackController.setPlayTimeoutBasePosition(position)
                }

                override fun invalidatePreload() {
                    this@PlaybackController.invalidatePreload()
                }

                override fun syncDecodeFromGlobal() {
                    config.syncDecodeFromGlobal()
                }

                override fun preloadConsumeResult(key: String?): Boolean = preload.consumeResult(key)

                override fun playFetcher(): PlayFetcher? = fetch.sourceFetcher()

                override fun resolverNextGen() {
                    resolver.nextGen()
                }

                override fun resolverCurrentGen(): Int = resolver.currentGen()

                override fun resolverIsParseResultCurrent(gen: Int): Boolean = resolver.isParseResultCurrent(gen)

                override fun resolverCancelParseTimeout() {
                    resolver.cancelParseTimeout()
                }
            },
        )

    public fun play(reset: Boolean) {
        clearCastAbort()
        starter.play(reset)
    }

    public fun isCrossContentReuseAllowed(): Boolean = starter.isCrossContentReuseAllowed()

    private fun playUrl(
        gen: Int,
        url: String,
        headers: HashMap<String, String>?,
    ) {
        starter.playUrl(gen, url, headers)
    }

    internal fun playUrl(
        url: String,
        headers: HashMap<String, String>?,
    ) {
        starter.playUrl(url, headers)
    }

    public fun goPlayUrl(
        url: String,
        headers: HashMap<String, String>?,
    ) {
        st = st.copy(localProxySession = SourcePolicy.isLocalProxyUrl(url))
        SlowOpenSignal.reset()
        starter.goPlayUrl(url, headers)
    }

    private val preload: PlaybackPreload =
        PlaybackPreload(
            object : PlaybackPreload.Host {
                override fun view(): PlaybackViewBridge? = this@PlaybackController.view

                override fun playFetcher(): PlayFetcher? = fetch.sourceFetcher()

                override fun ensureFetch() {
                    initFetch()
                }

                override fun onPreloadedResult(info: JSONObject?) {
                    st = st.copy(usedPreloadedResult = true)
                    fetch.deliver(info)
                }
            },
        )

    public fun initPreload() {
        preload.init()
    }

    internal fun onPlayerStateForPreload(playState: PlayState) {
        preload.onPlayerState(playState)
    }

    internal fun invalidatePreload() {
        preload.invalidate()
    }

    public fun destroyPreload() {
        preload.destroy()
    }

    private val music: MusicSessionDelegate =
        MusicSessionDelegate(
            object : MusicSessionDelegate.Host {
                override fun view(): PlaybackViewBridge? = this@PlaybackController.view

                override fun attemptState(): PlaybackAttemptState = st

                override fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState) {
                    this@PlaybackController.updateAttemptState(block)
                }

                override fun timeouts(): PlaybackTimeouts = this@PlaybackController.timeouts

                override fun vod(): PlaybackMedia? = this@PlaybackController.vod

                override fun currentSeries(
                    flag: String?,
                    index: Int,
                ): MediaEpisode? = this@PlaybackController.currentSeries(flag, index)

                override fun quality(): JSONObject? = qualityResult

                override fun isStartedPlayState(state: PlayState): Boolean = this@PlaybackController.isStartedPlayState(state)

                override fun retryAfterStartedError(): Boolean = this@PlaybackController.retryAfterStartedError()

                override fun initParse(
                    flag: String?,
                    useParse: Boolean,
                    playUrl: String,
                    url: String,
                ) {
                    this@PlaybackController.initParse(flag, useParse, playUrl, url)
                }

                override fun playUrl(
                    url: String,
                    headers: HashMap<String, String>?,
                ) {
                    this@PlaybackController.playUrl(url, headers)
                }
            },
        )

    public fun beginSwitchPlayback() {
        music.beginSwitchPlayback()
    }

    public fun playArtwork(): String? = music.playArtwork()

    public fun currentArtwork(): String? = music.currentArtwork()

    public fun playDanmu(): String? = music.playDanmu()

    public fun resumeDanmuSearch(): Unit = fetch.resumeDanmuSearch()

    public fun onDanmuChecked(danmu: String?) {
        music.setPlayDanmu(danmu)
    }

    public fun cancelInFlight() {
        cancelPlayTimeout()
        cancelSwitchLinePlayTimeout()
        cancelResolvePlayUrlTimeout()
        fetch.cancelPlayRequest()
        stopParse()
    }

    public fun stopPlaybackForPageExit() {
        sleepTimer.select(SleepChoice.Off)
        st = st.clearSessionFlags()
        music.resetAudioSession()
        timeouts.cancelPendingCompletionDrop()
        cancelInFlight()
        PlayerGateways.source().clearCurrentSourceKey()
        music.stopMusicSession()
    }

    public fun stopMusicSessionForFailedPlayback() {
        music.stopMusicSessionForFailedPlayback()
    }

    public fun stopMusicSession() {
        music.stopMusicSession()
    }

    internal fun onHostDestroy() {
        sleepTimer.select(SleepChoice.Off)
        st = st.clearSessionFlags()
        music.resetAudioSession()
        timeouts.cancelPendingCompletionDrop()
        cancelPlayTimeout()
        cancelResolvePlayUrlTimeout()
        stopParse()
        music.stopMusicSession()
        destroyPreload()
    }

    public fun isConfirmedAudioOnly(): Boolean = music.isConfirmedAudioOnly()

    internal fun isAudioOnlyContent(): Boolean = music.isAudioOnlyContent()

    public fun setMusicAudioOnly(enabled: Boolean) {
        music.setMusicAudioOnly(enabled)
    }

    internal fun handlePlayStateForMusicSession(playState: PlayState): Boolean = music.handlePlayStateForMusicSession(playState)

    internal fun ensureAudioOnlyRender() {
        music.ensureAudioOnlyRender()
    }

    public fun updateMusicSession() {
        music.updateMusicSession()
    }

    public fun selectQuality(position: Int): Boolean {
        clearCastAbort()
        return music.selectQuality(position)
    }

    internal companion object {
        @JvmStatic
        fun str(
            resId: Int,
            vararg args: Any?,
        ): String {
            val context = PlayerEnv.appContext
            return if (context == null) "" else PlayerText.get(context, resId, *args)
        }

        @JvmStatic
        fun extractHeaders(playResult: JSONObject?): HashMap<String, String>? = PlayResultHeaders.extractPlayHeaders(playResult)

        @JvmStatic
        @Throws(JSONException::class)
        fun putHeaders(
            target: JSONObject?,
            headers: HashMap<String, String>?,
        ) {
            if (target == null || headers == null) return
            for (key in headers.keys) {
                target.put(key, headers[key])
            }
        }

        @JvmStatic
        fun headerValue(
            headers: HashMap<String, String>?,
            name: String?,
        ): String? {
            if (headers == null || name == null) return null
            for (key in headers.keys) {
                if (name.equals(key, ignoreCase = true)) {
                    return headers[key]
                }
            }
            return null
        }

        @JvmStatic
        fun looksLikeAudioUrl(url: String?): Boolean {
            if (url == null || url.isEmpty()) return false
            var lower = url.lowercase(Locale.getDefault())
            val query = lower.indexOf('?')
            if (query >= 0) lower = lower.substring(0, query)
            val fragment = lower.indexOf('#')
            if (fragment >= 0) lower = lower.substring(0, fragment)
            return lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".aac") ||
                lower.endsWith(".flac") || lower.endsWith(".wav") || lower.endsWith(".ogg") ||
                lower.endsWith(".oga") || lower.endsWith(".opus") || lower.endsWith(".wma")
        }
    }
}
