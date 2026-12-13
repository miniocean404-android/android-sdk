package com.miniocean404.sdk.player.ui

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import com.miniocean404.sdk.player.ExoPlayer
import com.miniocean404.sdk.player.MyVideoView
import com.miniocean404.sdk.player.PageHost
import com.miniocean404.sdk.player.PlaybackController
import com.miniocean404.sdk.player.PlaybackEngine
import com.miniocean404.sdk.player.PlaybackHostApi
import com.miniocean404.sdk.player.PlaybackPage
import com.miniocean404.sdk.player.PlaybackService
import com.miniocean404.sdk.player.PlaybackSession
import com.miniocean404.sdk.player.PlaybackViewBridge
import com.miniocean404.sdk.player.PlayerGateways
import com.miniocean404.sdk.player.PlayerHelper
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.PreloadCoordinator
import com.miniocean404.sdk.player.VideoBackgroundPlayback
import com.miniocean404.sdk.player.VideoOrientation
import com.miniocean404.sdk.player.engine.MediaSources
import com.miniocean404.sdk.player.introSkipMillis
import com.miniocean404.sdk.player.state.PlayState
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.cast.DLNACastManager
import com.miniocean404.sdk.player.ui.controller.PlayerControlApi
import com.miniocean404.sdk.player.ui.controller.VideoPlayerController
import com.miniocean404.sdk.player.ui.danmu.DanmuLoadController
import com.miniocean404.sdk.player.ui.danmu.DanmuPosition
import com.miniocean404.sdk.player.ui.danmu.DanmuSendResult
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.model.CastVideo
import com.miniocean404.sdk.player.ui.state.CastSelection
import com.miniocean404.sdk.player.ui.state.PlayerUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.HashMap

private const val CAST_URL_WAIT_MS = 5_000L

public class PlayContainer(
    activity: Activity,
    viewContext: Context,
    private val mode: Mode,
) : FrameLayout(viewContext),
    PlaybackHostApi,
    PlaybackPage {
    public enum class Mode { VIDEO, AUDIO }

    public constructor(activity: Activity, viewContext: Context) : this(activity, viewContext, Mode.VIDEO)

    public constructor(activity: Activity) : this(activity, activity, Mode.VIDEO)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var castWaitJob: Job? = null

    private val trackSelector: TrackSelectorDelegate =
        TrackSelectorDelegate(
            object : TrackSelectorDelegate.Host {
                override fun player(): MyVideoView? = kernelView

                override fun context(): Context = hostContext

                override fun uiState(): PlayerUiState = playerController.getUiState()
            },
        )

    public var scheduler: PlaybackController
    private lateinit var surfaceSlot: FrameLayout
    internal var engine: PlaybackEngine? = null
    public var pageHostRef: PageHost? = null
    public var openAudioPlayback: (() -> Unit)? = null
    public var attachedActivity: Activity? = activity

    private val hostContext: Context = viewContext

    private val viewBridge: PlaybackViewBridge = PlayContainerViewBridge(this)

    internal val mediaActions = PlayerMediaExport(this, scope)

    private val controlListener: PlayContainerControlListener = PlayContainerControlListener(this)

    private val overlays: PlayContainerOverlays = PlayContainerOverlays(this)

    private val subtitles: PlayContainerSubtitles = PlayContainerSubtitles(this)

    internal var qualitySelectedListener: OnQualitySelectedListener? = null

    internal var videoSizeReadyListener: ((Boolean) -> Unit)? = null

    internal var touchBlocked = false

    private var ownedPlaybackKey: String? = null
    private var observedSession: PlaybackSession? = null
    private var observedPlaybackKey: String? = null
    internal var playbackRevision = 0L
        private set
    private var handedOver: Boolean = false
    private var hostSuspended: Boolean = false

    public var kernelView: MyVideoView? = null
    public lateinit var playerController: PlayerControlApi
    internal var handler: Handler? = null
    internal var previewExiting: Boolean = false
    internal var danmuLoadController: DanmuLoadController? = null
    private val videoDuration: Long = -1

    init {
        val e = PlaybackService.engine(activity)
        engine = e
        scheduler = e.controller()
        scheduler.setMusicAudioOnly(isAudioOnlyPage())
        LayoutInflater.from(viewContext).inflate(R.layout.sdk_player_ui_view_play_container, this, true)
        init()
        scheduler.attachViewBridge(viewBridge)
        engine?.attach(this)
    }

    override fun viewBridge(): PlaybackViewBridge = viewBridge

    override fun renderSlot(): ViewGroup = surfaceSlot

    override val playbackTaskId: Int? get() = attachedActivity?.taskId

    override fun isAudioOnlyPage(): Boolean = mode == Mode.AUDIO

    override fun onServiceStopped() {
        kernelView = null
        engine = null
    }

    public fun isAttached(): Boolean {
        if (handedOver || engine?.attachedPage() !== this) return false
        val host = pageHostRef
        if (host != null) return host.isPageAlive()
        return attachedActivity?.isFinishing == false
    }

    public fun setEpisodeSheetOpen(open: Boolean) {
        playerController.getUiState().setEpisodeSheetVisible(open)
    }

    internal fun uiState(): PlayerUiState = playerController.getUiState()

    internal fun interface OnQualitySelectedListener {
        fun onQualitySelected(position: Int)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = touchBlocked || super.onInterceptTouchEvent(ev)

    private fun notifyVideoSizeReady(portraitVideo: Boolean) {
        val deliver =
            Runnable {
                val listener = videoSizeReadyListener
                videoSizeReadyListener = null
                listener?.invoke(portraitVideo)
            }
        if (Looper.myLooper() == Looper.getMainLooper()) deliver.run() else post(deliver)
    }

    override fun hostResume() {
        if (handedOver || engine?.attachedPage()?.let { it !== this } == true) return
        previewExiting = false
        val restoredVideoIntent = engine?.videoHostVisible() == true
        val timerExpired = scheduler.expireSleepTimerIfDue()
        val resumeFromLifecycle = playerController.getUiState().lifecyclePaused && !restoredVideoIntent && !timerExpired
        playerController.setLifecyclePaused(false)
        PlayerLog.i(
            "echo-p2 hostResume claimed=" + hasClaimedPlayback() +
                " owns=" + ownsEngineContent() +
                " playing=" + (kernelView?.isPlaying ?: false) +
                " lifecyclePaused=" + resumeFromLifecycle +
                " suspended=" + hostSuspended +
                " handedOver=" + handedOver,
        )
        val resumedFromBackground = hostSuspended && !handedOver
        hostSuspended = false
        reattachIfOwnedByOther()
        if (resumedFromBackground) rebuildRenderViewAfterBackground()
        engine?.consumeServiceLostKeep(ownsEngineContent())
        val view = kernelView
        if (view != null && resumeFromLifecycle) {
            if (ownsEngineContent()) {
                view.resume()
            }
        }
    }

    private fun rebuildRenderViewAfterBackground() {
        val view = kernelView ?: return
        if (view.mediaPlayer == null) return
        if (engine?.attachedPage() !== this) return
        if (TextUtils.isEmpty(scheduler.startedPlaybackKey())) return
        val cfg = scheduler.playerCfg() ?: return
        if (cfg.optInt("pr", 1) != 1) return
        view.rebuildRenderView(1)
        PlayerLog.i("echo-p2 rebuild render view after background")
    }

    private fun reattachIfOwnedByOther() {
        handedOver = false
        val e = engine ?: return
        if (e.attachedPage() === this) return
        if (e.isReleased()) return
        if (e.isLiveMode()) e.exitLive()
        e.attach(this)
        val view = kernelView
        if (!ownsEngineContent() && view != null) {
            view.saveCurrentProgress()
        }
        if (view != null) {
            playerController.setKernelProvider(view)
            val state = view.playState
            if (view.mediaPlayer != null &&
                state != PlayState.IDLE && state != PlayState.ERROR &&
                ownsEngineContent()
            ) {
                rebindPlaybackOverlay()
            }
        }
        if (ownsEngineContent()) {
            syncSessionVod()
        }
        PlayerLog.i("echo-p4 re-attach after live/other page")
    }

    override fun hostPause() {
        (playerController as? VideoPlayerController)?.danmuComposer?.close()
        if (handedOver || engine?.attachedPage() !== this) return
        PlayerLog.i(
            "echo-p2 hostPause playing=" + (kernelView?.isPlaying ?: false) +
                " exiting=" + previewExiting,
        )
        hostSuspended = true
        val view = kernelView
        if (isAudioOnlyPage() || attachedActivity?.isInPictureInPictureMode == true) return
        if (view != null && !previewExiting && !scheduler.isConfirmedAudioOnly()) {
            (playerController as? VideoPlayerController)?.gestureActions?.cancelHold()
            if (!VideoBackgroundPlayback.enabled) {
                playerController.setLifecyclePaused(engine?.pauseVideoUntilForeground() == true)
                return
            }
            if (PlaybackService.ownsMediaSession(engine)) {
                // 系统面板可能在后台暂停或恢复，回前台时保留内核的实际状态。
                playerController.setLifecyclePaused(false)
                scheduler.updateMusicSession()
                return
            }
            playerController.setLifecyclePaused(view.isPlaying)
            view.pause()
        }
    }

    public fun ensurePlaybackActive() {
        clearCastAbort()
        val view = kernelView ?: return
        if (view.isPlaying) return
        when (view.playState) {
            PlayState.IDLE, PlayState.COMPLETED, PlayState.ERROR -> play(true)
            PlayState.PREPARING, PlayState.START_ABORT -> Unit
            else -> view.resume()
        }
    }

    public fun handOverToNextPage() {
        (playerController as? VideoPlayerController)?.danmuComposer?.close()
        val e = engine ?: return
        handedOver = true
        previewExiting = true
        e.detachForHandover(this, danmuLoadController?.temporarilyClosed == true)
    }

    override fun hostDestroy() {
        (playerController as? VideoPlayerController)?.danmuComposer?.close()
        PlayerLog.i("echo-music destroy: hostDestroy enter")
        if (engine?.attachedPage() === this) endCastPrepare()
        qualitySelectedListener = null
        videoSizeReadyListener = null
        if (!handedOver && engine?.attachedPage() === this && isAudioOnlyPage()) scheduler.setMusicAudioOnly(false)
        if (!handedOver) engine?.detach(this)
        overlays.destroy()
        subtitles.destroy()
        danmuLoadController?.destroy()
        danmuLoadController = null
        kernelView = null
        playerController.getUiState().clearOverlays()
        playerController.stopOther()
        attachedActivity = null
        pageHostRef = null
        handler?.removeCallbacksAndMessages(null)
        scope.cancel()
        PlayerLog.i("echo-music destroy: hostDestroy done")
    }

    private fun init() {
        initView()
        if (!isAudioOnlyPage()) overlays.initDanmuView()
    }

    internal fun applyDanmuSettings(reload: Boolean) = overlays.applyDanmuSettings(reload)

    public fun checkDanmu(
        danmu: String?,
        callback: DanmuLoadController.LoadCallback?,
    ): Unit = overlays.checkDanmu(danmu, callback)

    /** Appends one local comment to the currently owned episode on the UI thread. */
    public fun appendLocalDanmu(
        timeMs: Long,
        text: String,
        position: DanmuPosition,
        textColor: Int?,
        skinColor: Int?,
    ): Boolean = isAttached() && danmuLoadController?.appendLocalDanmu(timeMs, text, position, textColor, skinColor) == DanmuSendResult.Sent

    internal fun sendLocalDanmu(
        text: String,
        position: DanmuPosition,
        textColor: Int?,
        skinColor: Int?,
    ): DanmuSendResult {
        if (!isAttached()) return DanmuSendResult.Unavailable
        val view = kernelView ?: return DanmuSendResult.Unavailable
        val key = scheduler.currentSession()?.playbackKey() ?: return DanmuSendResult.Unavailable
        if (scheduler.startedPlaybackKey() != key || !ownsEngineContent() || view.mediaPlayer == null ||
            !view.playState.isInPlaybackState
        ) {
            return DanmuSendResult.Unavailable
        }
        return danmuLoadController?.appendLocalDanmu(view.currentPosition, text, position, textColor, skinColor)
            ?: DanmuSendResult.Unavailable
    }

    private fun sendComposerDanmu(
        text: String,
        position: DanmuPosition,
        textColor: Int?,
        skinColor: Int?,
    ): Boolean = sendLocalDanmu(text, position, textColor, skinColor) == DanmuSendResult.Sent

    internal fun startDanmuIfReady() = overlays.startDanmuIfReady()

    internal fun resetDanmuState() = overlays.resetDanmuState()

    internal fun reloadDanmuForPlayback() = overlays.reloadDanmuForPlayback()

    private fun initView() {
        handler =
            Handler(
                Looper.getMainLooper(),
                Handler.Callback { msg ->
                    when (msg.what) {
                        MSG_PARSE_TIMEOUT -> {
                            scheduler.stopParse()
                            overlays.errorWithRetry(
                                hostContext.getString(com.miniocean404.sdk.player.R.string.sdk_player_player_error_sniff),
                                false,
                            )
                        }
                    }
                    false
                },
            )
        surfaceSlot = findViewById(R.id.sdk_player_ui_surfaceSlot)
        val activity = attachedActivity ?: return
        val controller = VideoPlayerController(context)
        controller.bindActivity(activity)
        controller.sendDanmu = DanmuSender(::sendComposerDanmu)
        controller.danmakuView = findViewById(R.id.sdk_player_ui_danmaku)
        playerController = controller
        controller.onVideoSizeReady = { width, height ->
            if (VideoOrientation.isUsableSize(width, height)) {
                notifyVideoSizeReady(VideoOrientation.isPortrait(width, height))
            }
        }

        playerController.getLyricView().setTextSize(if (playerController.getUiState().previewMode) 16f else 24f)
        playerController.setCanChangePosition(true)
        playerController.setEnableInNormal(true)
        playerController.setGestureEnabled(true)
        kernelView = engine?.player()
        if (isAudioOnlyPage()) {
            kernelView?.setRenderViewFactory(
                com.miniocean404.sdk.player.host.EngineTextureRenderViewFactory
                    .create(),
            )
            if (kernelView?.renderIsSurface == true) kernelView?.switchRenderToTexture()
        }
        engine?.let { (playerController as? VideoPlayerController)?.bindVideoCodecFlow(it.videoCodec) }
        playerController.setListener(controlListener)
        if (kernelView != null) playerController.setKernelProvider(kernelView)
    }

    override fun showCast() {
        showCastDialog()
    }

    public fun showCastDialog() {
        if (MediaSources.isoHeaders(scheduler.webHeaderMap())) {
            PlayerLog.i("echo-iso-cast-blocked")
            Toast
                .makeText(
                    hostContext,
                    hostContext.getString(R.string.sdk_player_ui_player_iso_cast_unsupported),
                    Toast.LENGTH_SHORT,
                ).show()
            return
        }
        if (!isAttached()) return
        if (isAudioOnlyPage() && kernelView?.currentUrl.isNullOrBlank() && scheduler.webPlayUrl().isNullOrBlank()) {
            Toast.makeText(hostContext, hostContext.getString(R.string.sdk_player_ui_toast_no_cast_url), Toast.LENGTH_SHORT).show()
            return
        }
        updateCastMedia(scheduler.webPlayUrl())
        playerController.getUiState().openCastSheet(
            DLNACastManager
                .get()
                .playback.state.value.active,
            ::currentCastSelection,
        )
    }

    private fun selectedMediaUrl(): String? {
        val media = scheduler.vod() ?: return null
        return media.series
            ?.get(media.playFlag)
            ?.getOrNull(media.playIndex)
            ?.url
    }

    private fun updateCastMedia(resolvedUrl: String?) {
        val decodedUrl = kernelView?.currentUrl?.takeIf { ownsEngineContent() && scheduler.isSameStartedContent() }
        val url = (decodedUrl ?: resolvedUrl)?.takeIf { it.isNotBlank() } ?: selectedMediaUrl()
        val source = if (scheduler.isM3u8ProxyUrl(url)) scheduler.m3u8SourceUrl() else url
        playerController.getUiState().updateCastMedia(source, PlayerAppEnvHolder.impl?.castMediaPublisher)
    }

    private suspend fun currentCastSelection(): CastSelection? {
        if (!isAttached() || MediaSources.isoHeaders(scheduler.webHeaderMap())) return null
        val session = scheduler.currentSession() ?: return null
        val revision = playbackRevision
        val activeKey = session.playbackKey()
        val view = kernelView
        val decodedUrl = view?.currentUrl?.takeIf { ownsEngineContent() && scheduler.isSameStartedContent() }
        val castUrl = scheduler.getCastUrl(decodedUrl ?: scheduler.webPlayUrl())?.takeIf { it.isNotBlank() } ?: return null
        val headers: HashMap<String, String>? = scheduler.webHeaderMap()?.let { HashMap(it) }
        val title = castTitle()
        val scheme = Uri.parse(castUrl).normalizeScheme().scheme
        val local = scheme == null || scheme == "file" || scheme == "content"
        val selected = selectedMediaUrl()

        // 解析器可返回任意路径。只授权用户所选、且本集解码器已实际打开的视频。
        fun mediaUri(url: String?): Uri? =
            url?.let {
                if (it.startsWith('/')) Uri.fromFile(java.io.File(it)) else Uri.parse(it).normalizeScheme()
            }
        val selectedLocal = local && decodedUrl == castUrl && view.hasVideoOutput && mediaUri(selected) == mediaUri(castUrl)

        fun canSend() =
            isAttached() && playbackRevision == revision &&
                scheduler.currentSession() === session && session.playbackKey() == activeKey &&
                (!local || (selectedLocal && ownsEngineContent() && kernelView?.currentUrl == decodedUrl))
        if (!canSend()) return null
        val position = if (decodedUrl != null) view.currentPosition else scheduler.getSavedProgress(scheduler.progressKey())
        if (!canSend()) return null
        return CastSelection(CastVideo(castUrl, title, headers, position)) {
            if (canSend()) {
                playerController.setLifecyclePaused(false)
                kernelView?.pause()
            }
        }
    }

    internal fun openDanmuSearchSheet() = overlays.openDanmuSearchSheet()

    internal fun beginCastPrepare() {
        scheduler.beginCastPrepare()
    }

    internal fun beginCastWait() {
        cancelCastWait()
        castWaitJob =
            scope.launch {
                withTimeoutOrNull(CAST_URL_WAIT_MS) {
                    scheduler.webPlayUrlFlow.first { !it.isNullOrEmpty() }
                }
                endCastPrepare()
                showCast()
            }
    }

    internal fun cancelCastWait() {
        castWaitJob?.cancel()
        castWaitJob = null
    }

    internal fun clearCastAbort() {
        scheduler.clearCastAbort()
    }

    internal fun endCastPrepare() {
        if (!scheduler.isCastPrepareOnly()) return
        scheduler.closeCastPrepare()
        scheduler.stopParse()
        scheduler.cancelPlayTimeout()
        PlayerLog.i("echo-cast prepare end")
    }

    internal fun syncSessionVod() {
        val ui = playerController.getUiState()
        val session = scheduler.currentSession()
        val key = session?.playbackKey()
        if (session !== observedSession || key != observedPlaybackKey) {
            observedSession = session
            observedPlaybackKey = key
            playbackRevision++
            ui.dismissCapture()
            ui.dismissSharePanel()
        }
        ui.updateSessionVod(scheduler.vod())
        // 换集时解析器可能还留着上一集的地址，先按本集选择判断。
        updateCastMedia(null)
        (playerController as? VideoPlayerController)?.danmuComposer?.changeEpisode(key)
    }

    private fun castTitle(): String {
        val vod = scheduler.vod() ?: return "TVBox"
        val series = vod.series?.get(vod.playFlag)?.getOrNull(vod.playIndex)
        if (series != null) return vod.name + " " + series.name
        val name = vod.name
        return if (name.isNullOrEmpty()) "TVBox" else name
    }

    internal fun setSubtitle(path: String?) = subtitles.setSubtitle(path)

    internal fun selectMySubtitle() = subtitles.selectMySubtitle()

    internal fun setSubtitleViewTextStyle(style: Int) = subtitles.setSubtitleViewTextStyle(style)

    internal fun selectMyInternalSubtitle() = subtitles.selectMyInternalSubtitle()

    override fun onLocalSubtitlePicked(uri: Uri): Unit = subtitles.onLocalSubtitlePicked(uri)

    internal fun selectMyAudioTrack() {
        trackSelector.selectAudioTrack()
    }

    internal fun selectMyVideoTrack() {
        trackSelector.selectVideoTrack()
    }

    internal fun setTip(
        msg: String,
        loading: Boolean,
        err: Boolean,
    ) = overlays.setTip(msg, loading, err)

    internal fun hideTip() = overlays.hideTip()

    internal fun hideTipOnUiThread() = overlays.hideTipOnUiThread()

    internal fun showPreloadReady() = overlays.showPreloadReady()

    internal fun hidePreloadReady() = overlays.hidePreloadReady()

    internal fun errorWithRetry(
        err: String,
        finish: Boolean,
        playbackError: Boolean = false,
    ) = overlays.errorWithRetry(err, finish, playbackError)

    internal fun initSubtitleView() = subtitles.initSubtitleView()

    internal fun closeSubtitles() = subtitles.closeSubtitles()

    public fun trackMemoryKey(): String = subtitles.trackMemoryKey()

    private fun rebindPlaybackOverlay() {
        subtitles.initSubtitleView()
        overlays.checkDanmu(scheduler.playDanmu())
    }

    internal fun clearLyricView() = subtitles.clearLyricView()

    internal fun releasePlayerKernel() {
        val e = engine
        val view = kernelView
        if (e != null) {
            e.releasePlayer()
        } else if (view != null) {
            view.release()
        }
    }

    internal fun reviveEngineIfReleased(): Boolean {
        if (engine?.isReleased() == false) return false
        val activity = attachedActivity
        if (activity == null) return false
        scheduler.stopPlaybackForPageExit()
        val revived = PlaybackService.engine(activity)
        engine = revived
        (playerController as? VideoPlayerController)?.bindVideoCodecFlow(revived.videoCodec)
        scheduler = revived.controller()
        kernelView = revived.player()
        revived.attach(this)
        handedOver = false
        if (kernelView != null) {
            playerController.setKernelProvider(kernelView)
            danmuLoadController?.setVideoView(kernelView)
        }
        PlayerLog.i("echo-p2 revive engine after release")
        return true
    }

    override fun play(reset: Boolean) {
        reviveEngineIfReleased()
        scheduler.play(reset)
    }

    override fun selectQuality(position: Int): Boolean {
        val accepted = scheduler.selectQuality(position)
        if (accepted) qualitySelectedListener?.onQualitySelected(position)
        return accepted
    }

    override fun setData(session: PlaybackSession) {
        val current = engine
        if (current == null || current.isReleased()) {
            if (!reviveEngineIfReleased()) {
                PlayerLog.i("echo-p5 setData skipped: engine released")
                return
            }
        }
        val engineRef = engine ?: return
        val handover = engineRef.takePageHandover(session)
        val sameOwned = !scheduler.isCastPrepareOnly() && isSamePlaybackOwned(session, handover != null)
        PlayerLog.i(
            "echo-p2 setData: key=" + session.playbackKey() +
                " sameOwned=" + sameOwned +
                " mediaPlayer=" + (kernelView?.mediaPlayer != null) +
                " state=" + kernelView?.playState,
        )
        if (sameOwned) {
            PlayerLog.i("echo-p3 take over same playback: " + session.playbackKey())
            // 页面交接复用正在播放的会话，重新初始化会丢掉本次播放临时切换的解码方式。
            if (handover == null || scheduler.currentSession() !== session) engineRef.setData(session)
            scheduler.onSessionTakenOver(session.userPickedLine())
            syncSessionVod()
            playerController.setPlayerConfig(requireNotNull(scheduler.playerCfg()) { "player cfg missing on takeover" })
            scheduler.publishTitle()
            scheduler.clearTriedLines()
            if (handover != null) danmuLoadController?.temporarilyClosed = handover.danmuTemporarilyClosed
            rebindPlaybackOverlay()
            ownedPlaybackKey = session.playbackKey()
            playerController.adoptCurrentContent()
            alignInstanceConfigOnTakeover()
            return
        }
        val sameVodSwitch = !scheduler.isCastPrepareOnly() && isSameVodEpisodeSwitch(session)
        kernelView?.forgetVideoSize()
        engineRef.setData(session)
        syncSessionVod()
        playerController.setPlayerConfig(requireNotNull(scheduler.playerCfg()) { "player cfg missing on setData" })
        scheduler.clearTriedLines()
        ownedPlaybackKey = if (scheduler.isCastPrepareOnly()) null else session.playbackKey()
        scheduler.onNewPlayArmed(session.userPickedLine(), sameVodSwitch)
        playViaScheduler(false)
    }

    private fun isSameVodEpisodeSwitch(session: PlaybackSession): Boolean {
        val view = kernelView
        if (view == null || view.mediaPlayer == null) return false
        val started = scheduler.startedPlaybackKey() ?: return false
        return started.startsWith(session.vodKey())
    }

    internal fun playViaScheduler(reset: Boolean) {
        reviveEngineIfReleased()
        scheduler.play(reset)
    }

    internal fun replayCurrentAddress() {
        clearCastAbort()
        overlays.reloadDanmuForPlayback()
        val url = scheduler.webPlayUrl()
        if (url != null && !url.isEmpty()) {
            scheduler.stopParse()
            scheduler.initParseLoadFound()
            kernelView?.saveCurrentProgress()
            if (!scheduler.isCrossContentReuseAllowed()) releasePlayerKernel()
            scheduler.goPlayUrl(url, scheduler.webHeaderMap())
        } else {
            playViaScheduler(false)
        }
    }

    private fun alignInstanceConfigOnTakeover(): Boolean {
        val view = kernelView
        if (view == null) return false
        val cfg = scheduler.playerCfg() ?: return false
        view.setScreenScaleType(cfg.optInt("sc", 0))
        if (cfg.optInt("pl", 2) >= 10) return false
        // 基准必须用「配置里期望的渲染类型」，不能用渲染视图工厂：音乐页的
        // switchRenderToTexture 会把工厂改成 Texture，退出音乐页时工厂与配置不一致，
        // 会据此误判成渲染类型变更而白白重建内核。
        val renderChanged =
            !scheduler.isConfirmedAudioOnly() &&
                view.isSurfaceRenderMismatch(cfg.optInt("pr", 1))
        val decodeChanged = !PlayerHelper.isExoDecodeApplied(cfg)
        if (!renderChanged && !decodeChanged) return false
        PlayerLog.i(
            if (renderChanged) {
                "echo-render-changed: rebuild kernel on takeover"
            } else {
                "echo-exo-decode-changed: rebuild kernel on takeover"
            },
        )
        scheduler.beginNewPlay()
        controlListener.replay(false)
        return true
    }

    public fun hasClaimedPlayback(): Boolean = !TextUtils.isEmpty(ownedPlaybackKey)

    public fun ownsEngineContent(): Boolean {
        if (!hasClaimedPlayback()) return false
        return TextUtils.equals(ownedPlaybackKey, scheduler.startedPlaybackKey())
    }

    /** 调度器可自行换集或切线；真正启动后同步归属，后台恢复才能识别当前内容。 */
    internal fun adoptStartedPlayback() {
        if (engine?.attachedPage() !== this) return
        ownedPlaybackKey = scheduler.startedPlaybackKey()
        updateCastMedia(scheduler.webPlayUrl())
    }

    internal fun isPlaybackActive(): Boolean {
        val view = kernelView ?: return false
        return when (view.playState) {
            PlayState.PREPARING,
            PlayState.PREPARED,
            PlayState.PLAYING,
            PlayState.BUFFERING,
            PlayState.BUFFERED,
            -> true

            else -> false
        }
    }

    private fun isSamePlaybackOwned(
        session: PlaybackSession,
        fromHandover: Boolean,
    ): Boolean {
        val view = kernelView
        if (!fromHandover && PlayerGateways.progress().isIncognito() && view?.isPlaying != true) return false
        // 退出详情会保留暂停帧。新宿主只有通过页面交接才能接管该暂停状态。
        if (!fromHandover && view?.playState == PlayState.PAUSED && !ownsEngineContent()) return false
        if (!TextUtils.equals(scheduler.startedPlaybackKey(), session.playbackKey())) return false
        val e = engine ?: return false
        if (e.isLiveMode()) return false
        if (view == null || view.mediaPlayer == null) return false
        val state = view.playState
        return state != PlayState.ERROR && state != PlayState.IDLE
    }

    override fun onBackPressed(): Boolean = playerController.onBackPressed()

    internal fun isPortraitVideo(): Boolean = kernelView?.isPortraitVideo() == true

    internal fun hasVideoSize(): Boolean {
        val size = kernelView?.videoSize ?: return false
        return size.size >= 2 && size[0] > 0 && size[1] > 0
    }

    override fun setExitingPreview(exitingPreview: Boolean) {
        previewExiting = exitingPreview
    }

    override fun resumeFromMediaSession() {
        val view = kernelView ?: return
        view.start()
        scheduler.updateMusicSession()
    }

    override fun pauseFromMediaSession() {
        val view = kernelView ?: return
        view.pause()
        scheduler.updateMusicSession()
    }

    override fun stopFromMediaSession() {
        playerController.setLifecyclePaused(false)
        engine?.stopFromMediaSession()
    }

    override fun seekFromMediaSession(position: Long) {
        val view = kernelView ?: return
        view.seekTo(position)
        scheduler.updateMusicSession()
    }

    override fun playNext(rmProgress: Boolean) {
        reviveEngineIfReleased()
        scheduler.playAdjacentEpisode(true)
    }

    override fun playPrevious() {
        reviveEngineIfReleased()
        scheduler.playAdjacentEpisode(false)
    }

    override fun setPlayTitle(show: Boolean) {
        if (!show) {
            playerController.setTitle("")
            return
        }
        val vod = scheduler.vod()
        val vs = if (vod == null) null else scheduler.currentSeries(vod.playFlag, vod.playIndex)
        playerController.setTitle(
            if (vod == null) {
                ""
            } else if (vs == null) {
                vod.name
            } else {
                vod.name + " " + vs.name
            },
        )
    }

    internal fun buildPreloadSnapshot(): PreloadCoordinator.Snapshot? {
        try {
            val vod = scheduler.vod()
            val seriesMap = vod?.series
            if (vod == null || seriesMap == null) return null
            val episodes = seriesMap[vod.playFlag]
            if (episodes == null || vod.playIndex < 0 || vod.playIndex + 1 >= episodes.size) return null
            val next = episodes[vod.playIndex + 1]
            if (TextUtils.isEmpty(next.url)) return null
            val nextIndex = vod.playIndex + 1
            val nextKey = vod.sourceKey + vod.id + vod.playFlag + nextIndex + next.name
            val nextSubtKey = vod.sourceKey + "-" + vod.id + "-" + vod.playFlag + "-" + nextIndex + "-" + next.name + "-subt"
            val cfg = scheduler.playerCfg()
            val startSkipMs = introSkipMillis(cfg)
            val mediaPlayer = kernelView?.mediaPlayer
            val exoKernel = mediaPlayer is ExoPlayer
            return PreloadCoordinator.Snapshot(
                hostContext,
                scheduler.sourceKey(),
                vod.playFlag,
                scheduler.progressKey(),
                nextKey,
                next.url,
                nextSubtKey,
                startSkipMs,
                exoKernel,
            )
        } catch (th: Throwable) {
            PlayerLog.i("echo-preload-skip: snapshot error " + th)
            return null
        }
    }

    override fun setPreviewMode(previewMode: Boolean) {
        playerController.setPreviewMode(previewMode)
        playerController.getLyricView().setTextSize(if (previewMode) 16f else 24f)
        subtitles.applySubtitleTextSize()
    }

    override fun toggleControllerControls() {
        playerController.toggleControlBar()
    }

    override fun stopForSourceSwitch(tip: String) {
        endCastPrepare()
        val view = kernelView ?: return
        val position = view.currentPosition
        scheduler.beginSourceSwitch(position)
        view.pause()
        if (scheduler.isCrossContentReuseAllowed()) {
            view.saveCurrentProgress()
            PlayerLog.i("echo-switchSource keep player kernel for reuse")
        } else {
            releasePlayerKernel()
        }
        playerController.stopOther()
        overlays.resetDanmuState()
        PlayerLog.i("echo-switchSource stop at " + position + "ms, key=" + scheduler.progressKey())
        if (!TextUtils.isEmpty(tip)) setTip(tip, true, false)
    }

    override fun clearSourceSwitchTip() {
        if (!scheduler.isSwitchStopPending()) return
        hideTipOnUiThread()
    }

    internal fun stopForContentSwitch() {
        endCastPrepare()
        val view = kernelView ?: return
        if (!ownsEngineContent()) return
        scheduler.cancelInFlight()
        view.pause()
        view.saveCurrentProgress()
        view.stopPlaybackKeepPlayer()
    }

    public fun stopForExitFullscreen() {
        if (engine?.attachedPage() !== this) return
        val view = kernelView ?: return
        if (!hasClaimedPlayback()) return
        scheduler.cancelInFlight()
        playerController.setExitPaused(true)
        view.pause()
        view.saveCurrentProgress()
        view.stopPlaybackKeepPlayer()
        scheduler.stopMusicSession()
        if (isAudioOnlyPage()) {
            // 暂停的 ExoPlayer 会保留当前媒体，重开音乐页时应从已保存的进度重新起播。
            scheduler.clearStartedContent()
        } else if (PlayerGateways.progress().isIncognito()) {
            // 退出后丢弃无痕视频会话，防止关闭无痕时把保留在内核的进度写回。
            engine?.releasePlayer()
        }
        ownedPlaybackKey = null
    }

    internal inner class MyWebView(
        context: Context,
    ) : WebView(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean = false
    }

    internal companion object {
        private const val MSG_PARSE_TIMEOUT = 100
    }
}
