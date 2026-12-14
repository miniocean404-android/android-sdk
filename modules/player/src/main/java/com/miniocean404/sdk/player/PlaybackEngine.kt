package com.miniocean404.sdk.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import com.miniocean404.sdk.player.AppPlayerView
import com.miniocean404.sdk.player.KernelPlayer
import com.miniocean404.sdk.player.MyVideoView
import com.miniocean404.sdk.player.PlaybackHostApi
import com.miniocean404.sdk.player.PlaybackPage
import com.miniocean404.sdk.player.PlayerDecodeKind
import com.miniocean404.sdk.player.PlayerHelper
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.PrewarmPolicy
import com.miniocean404.sdk.player.R
import com.miniocean404.sdk.player.VideoCodecInfo
import com.miniocean404.sdk.player.VideoCodecObserver
import com.miniocean404.sdk.player.host.EngineSurfaceRenderViewFactory
import com.miniocean404.sdk.player.host.EngineTextureRenderViewFactory
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.state.PlayState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.HashMap

public class PlaybackEngine(
    context: Context,
) : PlaybackHostApi,
    VideoCodecObserver {
    private val appContext: Context = context.applicationContext

    private val _videoCodec = MutableStateFlow(VideoCodecInfo())

    public val videoCodec: StateFlow<VideoCodecInfo> = _videoCodec.asStateFlow()

    override val codecInfo: VideoCodecInfo
        get() = _videoCodec.value

    override fun onCodecInitialized(
        name: String,
        kind: PlayerDecodeKind,
    ) {
        _videoCodec.update {
            it.copy(decoderName = name, kind = kind, generation = it.generation + 1)
        }
    }

    override fun onCodecReleased() {
        _videoCodec.update { VideoCodecInfo(generation = it.generation + 1) }
    }

    private val videoView: MyVideoView

    private val controller: PlaybackController = PlaybackController()

    private val headlessView: HeadlessView = HeadlessView()

    private val main: Handler = Handler(Looper.getMainLooper())

    private val stateScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val progressSampler: PlaybackProgressSampler =
        PlaybackProgressSampler(
            object : PlaybackProgressSampler.Host {
                override fun playerView(): MyVideoView = videoView

                override fun playbackController(): PlaybackController = controller

                override fun isLive(): Boolean = liveMode
            },
        )

    private val progressSink: AppPlayerView.ProgressSink =
        object : AppPlayerView.ProgressSink {
            override fun saveProgress(
                url: String?,
                progress: Long,
            ) {
                progressSampler.onSinkSave(url, progress)
                if (controller.webPlayUrl() != null && progress > 0) {
                    controller.markPlaybackStarted()
                    activeView().hideTipOnUiThread()
                }
            }

            override suspend fun getSavedProgress(url: String?): Long = controller.getSavedProgress(url)
        }

    private var pageRef: WeakReference<PlaybackPage>? = null

    // 横竖屏交接短暂摘除页面时，原任务仍持有正在播放的内容。
    internal var playbackTaskId: Int? = null
        private set
    private var pendingHandover: PageHandover? = null
    private var released: Boolean = false

    private var pausedByLifecycle = false
    internal var waitingForVideoForeground = false
        private set
    private var liveMode: Boolean = false
    private var serviceLostKept: Boolean = false
    private var serviceLostWasPlaying: Boolean = false

    private val idleRelease: Runnable =
        Runnable {
            if (released || liveMode || attachedPage() != null) return@Runnable
            PlayerLog.i(TAG + " idle release: no host for " + (IDLE_RELEASE_DELAY_MS / 1000) + "s")
            release()
            PlaybackService.onEngineReleased(this@PlaybackEngine)
        }

    init {
        PlayerLog.i(TAG + " engine create")
        videoView = createPlayerView()
        controller.attachViewBridge(headlessView)
        controller.initFetch()
        controller.initPreload()
    }

    public fun player(): MyVideoView = videoView

    public fun controller(): PlaybackController = controller

    public fun attachedPage(): PlaybackPage? = pageRef?.get()

    internal fun headlessBridge(): PlaybackViewBridge = headlessView

    private fun createPlayerView(): MyVideoView {
        val ctx = PlayerEnv.viewContextWrapper(appContext)
        val view = MyVideoView(ctx)
        view.videoCodecObserver = this
        view.setRenderViewFactory(
            if (PlayerKv.get(PlayerKvKeys.PLAY_RENDER, 1) == 1) {
                EngineSurfaceRenderViewFactory.create()
            } else {
                EngineTextureRenderViewFactory.create()
            },
        )
        view.setExoDiskCacheEnabled(true)
        view.setProgressSink(progressSink)
        stateScope.launch {
            view.playStateFlow.collect { playState -> onPlayStateChanged(playState) }
        }
        return view
    }

    private fun onPlayStateChanged(playState: PlayState) {
        if (released) return
        // 退后台前已发出的播放通知可能晚于宿主挂起到达。
        if (waitingForVideoForeground && playState == PlayState.PLAYING) return
        progressSampler.onPlayStateChanged(playState)
        if (playState == PlayState.ERROR) {
            PlayerLog.i(
                "echo-player error: kernel=" +
                    (videoView.mediaPlayer?.javaClass?.simpleName ?: "null") +
                    " pos=" + videoView.currentPosition +
                    " started=" + controller.isPlaybackStarted() +
                    " url=" + controller.webPlayUrl(),
            )
        }
        if (playState == PlayState.PLAYING) {
            if (controller.isConfirmedAudioOnly()) {
                videoView.hideVideoFrameCover()
            } else {
                videoView.showVideoFrame()
            }
        }
        if (liveMode) return
        if (playState == PlayState.PLAYING) {
            controller.onPlayingAfterSleepTimer()
            controller.ensureAudioOnlyRender()
            controller.onPlayerStateForPreload(playState)
        }
        if (playState == PlayState.BUFFERING || playState == PlayState.BUFFERED) {
            controller.onPlayerStateForPreload(playState)
        }
        if (controller.webPlayUrl() != null && controller.isStartedPlayState(playState)) {
            controller.markPlaybackStarted()
            if (!released && !videoView.isVideoFrameCleared()) {
                activeView().hideTipOnUiThread()
            }
        }
        if (playState == PlayState.COMPLETED && controller.sleepTimer.onEpisodeEnd()) return
        if (controller.handlePlayStateForMusicSession(playState)) {
            return
        }
        val page = attachedPage()
        if (page != null && !page.isAudioOnlyPage()) {
            if (playState == PlayState.COMPLETED) {
                controller.onPlaybackCompleted()
                return
            }
            if (playState == PlayState.ERROR) controller.onKernelPlayError()
        }
        activeView().startDanmuIfReady()
    }

    internal fun enterLiveState(): Boolean {
        if (released || liveMode) return false
        val page = attachedPage()
        if (page != null) detach(page)
        controller.stopMusicSessionForFailedPlayback()
        PlaybackService.forceStopSession(appContext)
        liveMode = true
        serviceLostKept = false
        serviceLostWasPlaying = false
        setLiveFlag(true)
        cancelIdleRelease()
        PlayerLog.i(TAG + " re-enter live state (after vod takeover)")
        controller.clearSession()
        controller.clearStartedContent()
        videoView.setProgressSink(null)
        videoView.setExoDiskCacheEnabled(false)
        videoView.release()
        return true
    }

    internal fun enterLive() {
        if (released) return
        progressSampler.flushNow()
        controller.clearSession()
        controller.clearStartedContent()
        PlayerLog.i(TAG + " enter live mode")
        val page = attachedPage()
        if (page != null) detach(page)
        liveMode = true
        serviceLostKept = false
        serviceLostWasPlaying = false
        setLiveFlag(true)
        cancelIdleRelease()
        releasePlayer()
        videoView.setProgressSink(null)
        videoView.setExoDiskCacheEnabled(false)
        videoView.clearArtwork()
        videoView.showVideoFrame()
        controller.stopMusicSessionForFailedPlayback()
        PlaybackService.forceStopSession(appContext)
    }

    public fun exitLive() {
        if (released) return
        if (!liveMode) {
            PlayerLog.i(TAG + " exit live skipped: player taken over by vod page")
            return
        }
        videoView.release()
        exitLiveState()
        videoView.releaseController()
        PlayerLog.i(TAG + " live stream released")
        scheduleIdleRelease()
    }

    private fun scheduleIdleRelease() {
        main.removeCallbacks(idleRelease)
        if (released) return
        if (PrewarmPolicy.idleReleaseDelayMs(prewarmEnabled(), IDLE_RELEASE_DELAY_MS) == PrewarmPolicy.NO_IDLE_RELEASE) {
            PlayerLog.i(TAG + " idle release suppressed: kernel prewarm on")
            return
        }
        main.postDelayed(idleRelease, IDLE_RELEASE_DELAY_MS)
    }

    private fun cancelIdleRelease() {
        main.removeCallbacks(idleRelease)
    }

    private fun setLiveFlag(live: Boolean) {
        PlayerKv.put(PlayerKvKeys.PLAYER_IS_LIVE, live)
    }

    private fun exitLiveState() {
        if (released || !liveMode) return
        liveMode = false
        setLiveFlag(false)
        PlayerLog.i(TAG + " exit live mode")
        videoView.setProgressSink(progressSink)
        videoView.setExoDiskCacheEnabled(true)
    }

    public fun isLiveMode(): Boolean = liveMode

    public fun isReleased(): Boolean = released

    /** 用户配置的渲染类型：1=SurfaceView，其余=TextureView（与 PlayerHelper.updateCfg 一致）。 */
    private fun configuredRenderType(): Int = PlayerKv.get(PlayerKvKeys.PLAY_RENDER, 1)

    public fun attach(page: PlaybackPage) {
        if (released) return
        if (liveMode) exitLiveState()
        videoHostVisible()
        pageRef = WeakReference(page)
        playbackTaskId = page.playbackTaskId
        // 暂停交接不会再触发 PLAYING 来移除黑层，已有画面应随渲染容器一起保留。
        if (!videoView.playState.isInPlaybackState) videoView.coverVideoFrame()
        val bridge = page.viewBridge()
        controller.attachViewBridge(bridge)
        controller.playerCfg()?.let { bridge.applyPlayerConfig(it) }
        if (!page.isAudioOnlyPage()) {
            videoView.attachContainerTo(page.renderSlot())
            videoView.alignRenderViewToConfig(configuredRenderType())
        } else {
            videoView.detachContainerFromHost()
        }
        cancelIdleRelease()
        consumeServiceLostKeep(false)
        PlayerLog.i(TAG + " attach page=" + page.hashCode() + " key=" + (controller.currentSession()?.playbackKey() ?: "-"))
    }

    public fun detach(page: PlaybackPage) {
        detach(page, false)
    }

    public fun detachForHandover(page: PlaybackPage) {
        detachForHandover(page, false)
    }

    public class PageHandover internal constructor(
        internal val session: PlaybackSession,
        internal val playbackKey: String,
        public val danmuTemporarilyClosed: Boolean,
    )

    public fun detachForHandover(
        page: PlaybackPage,
        danmuTemporarilyClosed: Boolean,
    ) {
        if (released || liveMode || attachedPage() !== page) return
        pendingHandover =
            controller.currentSession()?.let {
                PageHandover(it, it.playbackKey(), danmuTemporarilyClosed)
            }
        detach(page, true)
    }

    /** 仅交给下一次绑定同一会话和剧集的页面。即使请求不匹配也消耗本次交接。 */
    public fun takePageHandover(session: PlaybackSession): PageHandover? {
        val pending = pendingHandover
        pendingHandover = null
        return pending?.takeIf { it.session === session && it.playbackKey == session.playbackKey() }
    }

    private fun detach(
        page: PlaybackPage,
        keepPlayback: Boolean,
    ) {
        if (released) return
        if (liveMode) return
        videoView.saveCurrentProgress()
        val cur = attachedPage()
        if (cur != null && cur !== page) return
        pageRef = null
        if (!keepPlayback) {
            playbackTaskId = null
            pendingHandover = null
            videoView.pause()
            videoView.stopPlaybackKeepPlayer()
            controller.stopPlaybackForPageExit()
            PlaybackService.forceStopSession(appContext)
        }
        videoView.releaseController()
        videoView.setDanmuView(null)
        videoView.detachContainerFromHost()
        controller.attachViewBridge(headlessView)
        scheduleIdleRelease()
        PlayerLog.i(TAG + (if (keepPlayback) " detach for handover page=" else " detach page=") + page.hashCode())
    }

    public fun releasePlayer() {
        if (released) return
        PlayerLog.i(TAG + " release player kernel (engine kept)")
        progressSampler.flushNow()
        videoView.release()
        controller.clearStartedContent()
    }

    internal fun prewarmKernel() {
        if (released) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { prewarmKernel() }
            return
        }
        if (videoView.mediaPlayer != null) return
        try {
            PlayerHelper.updateCfg(videoView, JSONObject())
            videoView.prewarmKernel()
            PlayerLog.i(TAG + " prewarm kernel")
        } catch (th: Throwable) {
            PlayerLog.e(TAG + " prewarm failed: " + th.message)
        }
    }

    internal fun onPrewarmPreferenceChanged(enabled: Boolean) {
        if (released) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { onPrewarmPreferenceChanged(enabled) }
            return
        }
        if (enabled) {
            cancelIdleRelease()
            prewarmKernel()
            return
        }
        if (PrewarmPolicy.shouldScheduleOnDisable(attachedPage() != null || liveMode)) {
            scheduleIdleRelease()
        }
    }

    internal fun discardStartedContentOf(owners: List<String>) {
        if (released) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { discardStartedContentOf(owners) }
            return
        }
        val current = controller.currentSession()
        if (current == null || owners.isEmpty()) return
        val owner = current.sourceKey() + "|" + current.vod().id
        if (!owners.contains(owner)) return
        PlayerLog.i("echo-progress discard-session owner=" + owner)
        controller.clearStartedContent()
    }

    internal fun markZeroStartKeys(keys: List<String>) {
        if (released || keys.isEmpty()) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { markZeroStartKeys(keys) }
            return
        }
        videoView.markZeroStartKeys(keys)
    }

    internal fun release() {
        if (released) return
        released = true
        serviceLostKept = false
        serviceLostWasPlaying = false
        setLiveFlag(false)
        PlayerLog.i(TAG + " engine release")
        progressSampler.flushNow()
        val page = attachedPage()
        pageRef = null
        page?.onServiceStopped()
        controller.attachViewBridge(headlessView)
        controller.onHostDestroy()
        PlaybackService.forceStopSession(appContext)
        videoView.releaseController()
        videoView.setDanmuView(null)
        videoView.detachContainerFromHost()
        videoView.release()
        controller.releaseFetch()
        controller.stopParse()
        controller.stopLoadWebView(true)
        onCodecReleased()
        stateScope.cancel()
        main.removeCallbacksAndMessages(null)
    }

    internal fun keepKernelAfterServiceDestroy() {
        if (released) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { keepKernelAfterServiceDestroy() }
            return
        }
        if (liveMode || !prewarmEnabled()) {
            PlayerLog.i(TAG + " engine released (service destroyed, keep off)")
            release()
            PlaybackService.onEngineReleased(this@PlaybackEngine)
            return
        }
        serviceLostKept = true
        serviceLostWasPlaying = videoView.isPlaying
        if (serviceLostWasPlaying) videoView.pause()
        controller.stopParse()
        controller.stopLoadWebView(true)
        PlayerLog.i(
            TAG + " engine kept (service destroyed, page=" + (attachedPage() != null) +
                ", playing=" + serviceLostWasPlaying + ")",
        )
    }

    public fun consumeServiceLostKeep(resumePlayback: Boolean) {
        if (!serviceLostKept) return
        serviceLostKept = false
        val wasPlaying = serviceLostWasPlaying
        serviceLostWasPlaying = false
        if (resumePlayback && wasPlaying) videoView.resume()
        controller.updateMusicSession()
    }

    internal fun isServiceLostKept(): Boolean = serviceLostKept

    private fun activeView(): PlaybackViewBridge {
        val page = attachedPage()
        return page?.viewBridge() ?: headlessView
    }

    override fun setData(session: PlaybackSession) {
        controller.startSession(session)
    }

    override fun play(reset: Boolean) {
        controller.play(reset)
    }

    override fun playNext(rmProgress: Boolean) {
        controller.playAdjacentEpisode(true)
    }

    override fun playPrevious() {
        controller.playAdjacentEpisode(false)
    }

    override fun selectQuality(position: Int): Boolean = false

    override fun setPreviewMode(previewMode: Boolean) {
    }

    override fun toggleControllerControls() {
    }

    override fun onBackPressed(): Boolean = false

    override fun setExitingPreview(exitingPreview: Boolean) {
    }

    override fun setPlayTitle(show: Boolean) {
    }

    override fun stopForSourceSwitch(tip: String) {
        controller.markStoppedForSourceSwitch()
        controller.stopMusicSessionForFailedPlayback()
    }

    override fun clearSourceSwitchTip() {
    }

    override fun showCast() {
    }

    override fun onLocalSubtitlePicked(uri: Uri) {
    }

    public fun videoHostVisible(): Boolean {
        if (!waitingForVideoForeground) return false
        controller.expireSleepTimerIfDue()
        waitingForVideoForeground = false
        videoView.setHostPlaybackSuspended(false)
        return true
    }

    public fun pauseVideoUntilForeground(): Boolean {
        waitingForVideoForeground = true
        val wasRequested = videoView.setHostPlaybackSuspended(true)
        controller.stopMusicSession()
        return wasRequested
    }

    override fun hostResume() {
        videoHostVisible()
        if (!controller.expireSleepTimerIfDue() && pausedByLifecycle) videoView.resume()
        pausedByLifecycle = false
    }

    override fun hostPause() {
        if (controller.isConfirmedAudioOnly() || attachedPage()?.isAudioOnlyPage() == true) return
        if (VideoBackgroundPlayback.enabled && PlaybackService.ownsMediaSession(this)) return
        if (!VideoBackgroundPlayback.enabled) {
            pausedByLifecycle = false
            pauseVideoUntilForeground()
            return
        }
        pausedByLifecycle = videoView.isPlaying
        videoView.pause()
    }

    override fun hostDestroy() {
    }

    override fun resumeFromMediaSession() {
        videoView.start()
        controller.updateMusicSession()
    }

    override fun pauseFromMediaSession() {
        pausedByLifecycle = false
        videoView.pause()
        controller.updateMusicSession()
    }

    override fun stopFromMediaSession() {
        pausedByLifecycle = false
        serviceLostWasPlaying = false
        videoView.pause()
        when (videoView.playState) {
            PlayState.PREPARING, PlayState.PREPARED, PlayState.BUFFERING, PlayState.BUFFERED -> videoView.stopPlaybackKeepPlayer()
            else -> Unit
        }
        controller.stopMusicSession()
    }

    override fun seekFromMediaSession(position: Long) {
        videoView.seekTo(position)
        controller.updateMusicSession()
    }

    private inner class HeadlessView : PlaybackViewBridge {
        override fun isPageAlive(): Boolean = !released

        override fun runOnUi(action: Runnable) {
            main.post(action)
        }

        override fun context(): Context = appContext

        override fun playbackHost(): PlaybackHostApi = this@PlaybackEngine

        override fun toast(text: CharSequence) {
        }

        override fun showTip(
            msg: String,
            loading: Boolean,
            error: Boolean,
        ) {
        }

        override fun hideTipOnUiThread() {
        }

        override fun showErrorWithRetry(
            err: String,
            finish: Boolean,
        ) {
        }

        override fun requestNotificationPermission() {
        }

        override fun playState(): PlayState = if (released) PlayState.IDLE else videoView.playState

        override fun currentPosition(): Long = if (released) 0 else videoView.currentPosition

        override fun duration(): Long = if (released) 0 else videoView.duration

        override fun isPlaying(): Boolean = !released && videoView.isPlaying

        override fun mediaPlayer(): KernelPlayer? = if (released) null else videoView.mediaPlayer

        override fun isKernelErrored(): Boolean = !released && videoView.isKernelErrored()

        override fun currentUrl(): String? = if (released) null else videoView.currentUrl

        override fun onSessionVodUpdated(vod: PlaybackMedia) {
        }

        override fun releasePlayer() {
            this@PlaybackEngine.releasePlayer()
        }

        override fun setTitle(title: String) {
        }

        override fun stopOtherPlayers() {
        }

        override fun resetDanmu() {
        }

        override fun clearLyric() {
        }

        override fun clearArtwork() {
            if (!released) videoView.clearArtwork()
        }

        override fun clearVideoFrame() {
            if (!released) videoView.clearVideoFrame()
        }

        override fun setSubtitleViewVisible(visible: Boolean) {
        }

        override fun onNewPlayStarted(sameContent: Boolean) {
        }

        override fun applyPlayerConfigToView(forceKernel: Int) {
        }

        override fun useTextureRenderForAudio() {
        }

        override fun switchRenderToTexture() {
            if (!released && videoView.renderIsSurface) videoView.switchRenderToTexture()
        }

        override fun ensureRenderViewMatchesConfig() {
            if (!released) videoView.ensureRenderViewMatchesConfig()
        }

        override fun playExternalPlayer(
            playerType: Int,
            url: String,
            title: String,
            subtitle: String?,
            headers: HashMap<String, String>?,
            progress: Long,
        ): Boolean = false

        override fun playM3u8(
            url: String,
            headers: HashMap<String, String>,
        ) {
            startVideoPlayback(url, headers, false)
        }

        override fun playM3u8(
            url: String,
            headers: HashMap<String, String>?,
            gen: Int,
        ) {
            if (!controller.isParseResultCurrent(gen)) return
            startVideoPlayback(url, headers, false)
        }

        override fun startVideoPlayback(
            url: String,
            headers: HashMap<String, String>?,
            forceExoPlayer: Boolean,
        ) {
            if (released) return
            controller.startVideoPlayback(
                videoView,
                url,
                headers,
                forceExoPlayer,
                releaseKernel = { releasePlayer() },
                trackMemoryKey = "",
            )
        }

        override fun switchPlayerKernel(): Boolean = true

        override fun applyPlayerConfig(cfg: JSONObject) {
        }

        override fun videoCodecInfo(): VideoCodecInfo = videoCodec.value

        override fun firstUrlByArray(url: String): String = PlayerUrls.firstUrlByArray(url)

        override fun setArtwork(url: String) {
            if (!released) videoView.setArtwork(url)
        }

        override fun showParse(show: Boolean) {
        }

        override fun checkDanmu(
            danmaku: String,
            onFailed: Runnable?,
        ) {
        }

        override fun encodeUrl(url: String): String = PlayerUrls.encodeUrl(url)

        override fun evaluateScript(
            url: String,
            webView: WebView?,
        ) {
        }

        override fun newSniffWebView(): WebView? = null

        override fun attachSniffWebView(webView: WebView) {
        }

        override fun startDanmuIfReady() {
        }

        override fun buildPreloadSnapshot(): PreloadCoordinator.Snapshot? = null

        override fun showPreloadReadyTip() {
        }

        override fun hidePreloadReadyTip() {
        }

        override fun onLinesExhausted(): Boolean = false
    }

    internal companion object {
        private const val TAG = "echo-p2"

        private const val IDLE_RELEASE_DELAY_MS = 60_000L

        private fun prewarmEnabled(): Boolean = PlayerKv.get(PlayerKvKeys.KERNEL_PREWARM, PlayerKvKeys.KERNEL_PREWARM_DEFAULT)
    }
}
