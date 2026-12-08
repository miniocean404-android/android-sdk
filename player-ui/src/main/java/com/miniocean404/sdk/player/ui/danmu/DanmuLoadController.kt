package com.miniocean404.sdk.player.ui.danmu

import android.graphics.Typeface
import android.os.Build
import android.view.View
import com.miniocean404.sdk.player.MyVideoView
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.state.PlayState
import com.miniocean404.sdk.player.ui.DanmuHelper
import com.miniocean404.sdk.player.ui.DanmuMode
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.UiPlayerUtils
import com.miniocean404.sdk.player.ui.controller.PlayerControlApi
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import master.flame.danmaku.danmaku.model.BaseDanmaku
import master.flame.danmaku.danmaku.model.IDisplayer
import master.flame.danmaku.danmaku.model.android.DanmakuContext
import master.flame.danmaku.ui.widget.DanmakuView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

private const val DANMU_FONT_WEIGHT = 500
private const val DANMU_MARGIN_DP = 12
private const val DANMU_PLACEHOLDER_MAX_COUNT = 2
private const val DANMU_PLACEHOLDER_MAX_RETRY = 2
private const val DANMU_PLACEHOLDER_RETRY_BASE_MS = 3000L

public class DanmuLoadController internal constructor(
    private var videoView: MyVideoView?,
    private val controller: PlayerControlApi?,
    private val danmuView: DanmakuView?,
    private val playbackKey: () -> String?,
) {
    internal constructor(videoView: MyVideoView?, controller: PlayerControlApi?, danmuView: DanmakuView?) :
        this(videoView, controller, danmuView, { null })

    public fun interface LoadCallback {
        public fun onFailed()
    }

    private val danmakuContext: DanmakuContext = DanmakuContext.create()

    private val danmuTypeface: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.DEFAULT, DANMU_FONT_WEIGHT, false)
        } else {
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    }

    private val danmuMarginPx: Int by lazy {
        val context = danmuView?.context ?: return@lazy DANMU_MARGIN_DP
        UiPlayerUtils.dp2px(context, DANMU_MARGIN_DP.toFloat())
    }
    private val loadSeq = AtomicInteger()
    private var executor: ExecutorService? = null
    private var danmuText: String = ""
    private var timeline: DanmuTimeline? = null
    private var visibleTimeline: VisibleDanmuTimeline? = null

    internal fun currentDanmu(): List<DanmuCue> =
        if (isOpen) visibleTimeline?.at(videoView?.currentPosition ?: 0L).orEmpty() else emptyList()

    private class EpisodeComments {
        val entries = mutableMapOf<String, MutableList<DanmuCue>>()
    }

    private fun localDanmu(): List<DanmuCue> {
        val key = playbackKey() ?: return emptyList()
        val store = videoView?.getTag(R.id.sdk_player_ui_player_danmu_episode_comments) as? EpisodeComments
        return store?.entries?.get(key).orEmpty()
    }

    internal fun appendLocalDanmu(
        timeMs: Long,
        text: String,
        position: DanmuPosition,
        textColor: Int?,
        skinColor: Int?,
    ): DanmuSendResult {
        val view = videoView ?: return DanmuSendResult.Unavailable
        val key = playbackKey() ?: return DanmuSendResult.Unavailable
        if (!ownsDanmuView() || timeMs < 0) return DanmuSendResult.Unavailable
        val message = text.trim()
        if (message.isEmpty()) return DanmuSendResult.Empty

        val cue = DanmuCue(timeMs, position.type, 25f, textColor ?: 0xffffff, message, false, true, skinColor)
        val result = DanmuHelper.filters().localSendResult(DanmuHelper.getMode(), cue)
        if (result != DanmuSendResult.Sent) return result

        val store =
            (view.getTag(R.id.sdk_player_ui_player_danmu_episode_comments) as? EpisodeComments) ?: EpisodeComments().also {
                view.setTag(R.id.sdk_player_ui_player_danmu_episode_comments, it)
            }
        store.entries.getOrPut(key, ::mutableListOf).add(cue)
        controller?.setHasDanmu(true)
        if (isVideoReady()) prepare(danmuText) else pendingPrepare = true
        return DanmuSendResult.Sent
    }

    private fun hasDanmu(): Boolean = danmuText.isNotEmpty() || localDanmu().isNotEmpty()

    private var danmuTitle: String = ""
    private var danmuEpisode: String = ""
    private var startedSeq: Int = -1
    private var pendingPrepare: Boolean = false
    internal var temporarilyClosed = false
    internal val isOpen: Boolean get() = !temporarilyClosed && DanmuHelper.isOpen()
    private var placeholderRetryCount: Int = 0

    private var overlayHidden: Boolean = false
    private var loadCallback: LoadCallback? = null

    init {
        danmakuContext.updateMethod = 0
        videoView?.setDanmuView(danmuView)
        applySettings(false)
    }

    internal fun setVideoView(videoView: MyVideoView?) {
        this.videoView = videoView
        if (videoView != null && danmuView != null) {
            videoView.setDanmuView(danmuView)
        }
    }

    internal fun applySettings(reload: Boolean) {
        if (danmuView == null) return
        if (!isOpen) {
            close()
            controller?.setHasDanmu(hasDanmu())
            return
        }
        val maxLines = HashMap<Int, Int>()
        val maxLine = DanmuHelper.getMaxLine()
        maxLines[BaseDanmaku.TYPE_FIX_TOP] = maxLine
        maxLines[BaseDanmaku.TYPE_SCROLL_RL] = maxLine
        maxLines[BaseDanmaku.TYPE_SCROLL_LR] = maxLine
        maxLines[BaseDanmaku.TYPE_FIX_BOTTOM] = maxLine
        danmakuContext
            .setMaximumLines(maxLines)
            .setScrollSpeedFactor(DanmuHelper.getSpeed())
            .setDanmakuTransparency(DanmuHelper.getAlpha())
            .setScaleTextSize(DanmuHelper.getSizeScale())
            .setTypeface(danmuTypeface)
        danmakuContext
            .setDanmakuStyle(IDisplayer.DANMAKU_STYLE_STROKEN, 4f)
            .setDanmakuMargin(danmuMarginPx)
        if (danmuView.isPrepared && !reload) danmuView.forceRender()
        if (reload && hasDanmu()) {
            if (isVideoReady()) prepare(danmuText) else pendingPrepare = true
        }
    }

    internal fun check(danmu: String?) {
        check(danmu, "", "")
    }

    internal fun check(
        danmu: String?,
        title: String?,
        episode: String?,
    ) {
        check(danmu, title, episode, null)
    }

    internal fun check(
        danmu: String?,
        title: String?,
        episode: String?,
        callback: LoadCallback?,
    ) {
        loadCallback = callback
        loadSeq.incrementAndGet()
        startedSeq = -1
        pendingPrepare = false
        placeholderRetryCount = 0
        val nextSource = danmu.orEmpty().trim()
        if (nextSource != danmuText) timeline = null
        visibleTimeline = null
        danmuText = nextSource
        danmuTitle = if (title.isNullOrEmpty()) "" else title
        danmuEpisode = if (episode.isNullOrEmpty()) "" else episode
        releaseView()
        val hasDanmu = hasDanmu()
        controller?.setHasDanmu(hasDanmu)
        if (!hasDanmu || !isOpen) {
            setViewVisible(false)
            return
        }
        setViewVisible(true)
        if (!isVideoReady()) {
            pendingPrepare = true
            return
        }
        prepare(danmuText)
    }

    internal fun startIfReady() {
        if (pendingPrepare && hasDanmu() && isOpen && isVideoReady()) {
            pendingPrepare = false
            prepare(danmuText)
            return
        }
        startIfReady(loadSeq.get())
    }

    internal fun reset() {
        temporarilyClosed = false
        if (ownsDanmuView()) PlayerAppEnvHolder.get().cancelDanmakuSearch()
        placeholderRetryCount = 0
        danmuText = ""
        timeline = null
        visibleTimeline = null
        danmuTitle = ""
        danmuEpisode = ""
        pendingPrepare = false
        loadCallback = null
        loadSeq.incrementAndGet()
        startedSeq = -1
        controller?.setHasDanmu(false)
        releaseView()
    }

    internal fun close() {
        visibleTimeline = null
        loadSeq.incrementAndGet()
        startedSeq = -1
        pendingPrepare = false
        placeholderRetryCount = 0
        releaseView()
    }

    internal fun toggleTemporaryDanmu(): Boolean? {
        if (!DanmuHelper.isOpen()) return null
        temporarilyClosed = !temporarilyClosed
        applyMode()
        return !temporarilyClosed
    }

    internal fun toggle(): Boolean {
        temporarilyClosed = false
        DanmuHelper.cycleMode()
        applyMode()
        return isOpen
    }

    internal fun selectMode(mode: DanmuMode) {
        val configuredMode = DanmuHelper.getMode()
        if (mode == configuredMode && !temporarilyClosed) return
        temporarilyClosed = false
        if (mode != configuredMode) DanmuHelper.setMode(mode)
        applyMode()
    }

    private fun applyMode() {
        if (isOpen) {
            applySettings(false)
            reloadForPlayback()
            startIfReady()
        } else {
            close()
        }
        controller?.setHasDanmu(hasDanmu())
    }

    internal fun reloadForPlayback() {
        loadSeq.incrementAndGet()
        startedSeq = -1
        placeholderRetryCount = 0
        releaseView()
        pendingPrepare = hasDanmu() && isOpen
    }

    internal fun setOverlayHidden(hidden: Boolean) {
        if (overlayHidden == hidden) return
        overlayHidden = hidden
        if (hidden) {
            setViewVisible(false)
        } else {
            applyVisibility()
        }
    }

    private fun applyVisibility() {
        if (danmuView == null) return
        setViewVisible(
            isOpen &&
                (hasDanmu() || pendingPrepare || danmuView.isPrepared),
        )
    }

    private fun setViewVisible(visible: Boolean) {
        val view = danmuView ?: return
        if (!visible) {
            view.animate().cancel()
            view.alpha = 1f
        }
        view.visibility = if (visible && !overlayHidden) View.VISIBLE else View.GONE
    }

    internal fun destroy() {
        reset()
        executor?.shutdownNow()
        executor = null
    }

    private fun prepare(danmu: String) {
        if (!isOpen) return
        val local = localDanmu().toList()
        if (danmu.isEmpty() && local.isEmpty()) return
        pendingPrepare = false
        val seq = loadSeq.incrementAndGet()
        startedSeq = -1
        PlayerLog.i(
            "echo-danmu load title: " +
                safeLog(
                    danmuTitle,
                ) + ", episode: " + safeLog(danmuEpisode) + ", source: " + getSourceSummary(danmu),
        )
        var worker = executor
        if (worker == null || worker.isShutdown) {
            worker = Executors.newSingleThreadExecutor()
            executor = worker
        }
        val cachedTimeline = timeline
        val mode = DanmuHelper.getMode()
        val filters = DanmuHelper.filters()
        worker.execute {
            val sourceParser =
                if (cachedTimeline == null && danmu.isNotEmpty()) {
                    Parser(danmu) { seq != loadSeq.get() }
                } else {
                    null
                }
            if (seq != loadSeq.get()) return@execute
            val sourceTimeline = cachedTimeline ?: sourceParser?.timeline ?: DanmuTimeline(emptyList())
            val parser = if (sourceParser != null && local.isEmpty()) sourceParser else Parser(sourceTimeline, mode, filters, local)
            if (seq != loadSeq.get()) return@execute
            val danmuCount = parser.getDanmuCount()
            PlayerLog.i("echo-danmu parsed count: $danmuCount")
            val view = danmuView ?: return@execute
            view.post {
                if (seq != loadSeq.get() || !ownsDanmuView()) return@post
                try {
                    view.release()
                    videoView?.setDanmuView(view)
                    if (danmuCount <= 0 && local.isEmpty()) {
                        PlayerLog.e("echo-danmu empty after parse")
                        setViewVisible(false)
                        notifyLoadFailed(seq)
                        return@post
                    }
                    if (local.isEmpty() && cachedTimeline == null && retryPlaceholderLoad(seq, danmu, danmuCount)) return@post
                    placeholderRetryCount = 0
                    timeline = parser.timeline.takeIf { it.size > 0 }
                    visibleTimeline = parser.visibleTimeline
                    view.prepare(parser, danmakuContext)
                    val sourceFailed = danmu.isNotEmpty() && danmuCount <= 0
                    if (!sourceFailed) clearLoadCallback(seq)
                    setViewVisible(isOpen)
                    videoView?.startDanmuClock()
                    startIfReady(seq)
                    view.postDelayed({ startIfReady(seq) }, 300)
                    view.postDelayed({ startIfReady(seq) }, 1000)
                    if (sourceFailed) notifyLoadFailed(seq)
                } catch (th: Throwable) {
                    PlayerLog.e("echo-danmu prepare error: " + th.message)
                    setViewVisible(false)
                    notifyLoadFailed(seq)
                }
            }
        }
    }

    private fun retryPlaceholderLoad(
        seq: Int,
        danmu: String,
        count: Int,
    ): Boolean {
        if (!danmu.startsWith("http")) return false
        if (count > DANMU_PLACEHOLDER_MAX_COUNT) return false
        if (placeholderRetryCount >= DANMU_PLACEHOLDER_MAX_RETRY) return false
        val view = danmuView ?: return false
        placeholderRetryCount++
        val delayMs = DANMU_PLACEHOLDER_RETRY_BASE_MS * placeholderRetryCount
        PlayerLog.i("echo-danmu placeholder retry=$placeholderRetryCount delay=$delayMs count=$count")
        view.postDelayed({
            if (seq != loadSeq.get()) return@postDelayed
            prepare(danmu)
        }, delayMs)
        return true
    }

    private fun clearLoadCallback(seq: Int) {
        if (seq == loadSeq.get()) loadCallback = null
    }

    private fun notifyLoadFailed(seq: Int) {
        if (seq != loadSeq.get() || loadCallback == null) return
        val callback = loadCallback
        loadCallback = null
        callback?.onFailed()
    }

    private fun startIfReady(seq: Int) {
        val view = videoView
        val danmu = danmuView
        if (seq != loadSeq.get() ||
            seq == startedSeq ||
            view == null ||
            !ownsDanmuView() ||
            !view.isPlaying ||
            danmu == null ||
            !danmu.isPrepared ||
            !isOpen
        ) {
            return
        }
        val position = view.currentPosition
        setViewVisible(true)
        danmu.seekTo(position)
        danmu.start(position)
        view.startDanmuClock()
        startedSeq = seq
        PlayerLog.i("echo-danmu start at: $position")
    }

    private fun isVideoReady(): Boolean {
        val view = videoView ?: return false
        val state = view.playState
        return state == PlayState.PREPARED ||
            state == PlayState.BUFFERED ||
            state == PlayState.PLAYING ||
            state == PlayState.PAUSED
    }

    private fun releaseView() {
        if (ownsDanmuView()) videoView?.stopDanmuClock()
        val view = danmuView ?: return
        try {
            view.release()
        } catch (th: Throwable) {
            PlayerLog.e("DanmuLoadController", "danmu view release failed", th)
        }
        setViewVisible(false)
    }

    private fun ownsDanmuView(): Boolean = danmuView != null && videoView?.getDanmuView() === danmuView

    private fun getSourceSummary(danmu: String?): String {
        if (danmu.isNullOrEmpty()) return ""
        if (danmu.startsWith("http") || danmu.startsWith("file")) return danmu
        return "inline xml length=" + danmu.length
    }

    private fun safeLog(text: String?): String = if (text.isNullOrEmpty()) "" else text
}
