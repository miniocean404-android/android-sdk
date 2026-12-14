package com.miniocean404.sdk.player

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Choreographer
import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.miniocean404.sdk.player.ExoPlayer
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.VideoOrientation
import com.miniocean404.sdk.player.host.EngineSurfaceRenderViewFactory
import com.miniocean404.sdk.player.host.EngineTextureRenderViewFactory
import com.miniocean404.sdk.player.host.TextureRenderHost
import com.miniocean404.sdk.player.state.PlayState
import master.flame.danmaku.controller.DrawHandler
import master.flame.danmaku.danmaku.model.BaseDanmaku
import master.flame.danmaku.danmaku.model.DanmakuTimer
import master.flame.danmaku.ui.widget.DanmakuView
import kotlin.math.abs

private const val DANMU_SMALL_SEEK_MS = 5000L
private const val DANMU_SEEK_FADE_IN_DELAY_MS = 80L
private const val DANMU_SEEK_FADE_IN_MS = 250L
private const val DANMU_CATCH_UP_MIN_STEP_MS = 32L
private const val DANMU_CATCH_UP_FRAMES = 20
private const val DANMU_CATCH_UP_DONE_MS = 50L
private const val DANMU_CLOCK_UNAVAILABLE_MS = -1L

public class MyVideoView :
    AppPlayerView,
    DrawHandler.Callback {
    private var danmuView: DanmakuView? = null

    @Volatile
    private var danmuClockMs: Long = DANMU_CLOCK_UNAVAILABLE_MS

    @Volatile
    private var danmuClockRunning: Boolean = false

    @Volatile
    private var danmuCatchUp: Boolean = false

    private var danmuFadeInRunnable: Runnable? = null

    private val danmuClockHandler = Handler(Looper.getMainLooper())

    private val danmuClockChoreographer: Choreographer
        get() = Choreographer.getInstance()

    private val danmuClockTick =
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!danmuClockRunning) return
                // 跳转、缓冲和恢复播放时，弹幕随内核报告的媒体位置更新。
                if (isInPlaybackState()) danmuClockMs = currentPosition
                danmuClockChoreographer.postFrameCallback(this)
            }
        }

    private var artworkView: ImageView? = null

    private var artworkDisposable: PlayerEnv.Handle? = null

    private var frameCover: View? = null

    private var mExoDiskCacheEnabled: Boolean = false

    private var mKernelRebuildRequired: Boolean = false

    private var mTrackMemoryKey: String = ""

    @JvmOverloads
    public constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
        super(context, attrs, defStyleAttr)

    public val exoPlayer: ExoPlayer?
        get() = mMediaPlayer as? ExoPlayer

    internal fun setExoDiskCacheEnabled(enabled: Boolean) {
        mExoDiskCacheEnabled = enabled
        applyExoDiskCacheFlag()
    }

    internal fun setTrackMemoryKey(key: String?) {
        mTrackMemoryKey = key ?: ""
        applyTrackMemoryKey()
    }

    override fun initPlayer() {
        super.initPlayer()
        applyExoDiskCacheFlag()
        applyTrackMemoryKey()
    }

    private fun applyTrackMemoryKey() {
        exoPlayer?.setContentKey(mTrackMemoryKey)
    }

    private fun applyExoDiskCacheFlag() {
        exoPlayer?.setUseDiskCache(mExoDiskCacheEnabled)
    }

    public val playState: PlayState
        get() = mMediaPlayer?.playState ?: PlayState.IDLE

    public fun isKernelErrored(): Boolean = mMediaPlayer != null && playState == PlayState.ERROR

    public fun requireKernelRebuild() {
        mKernelRebuildRequired = true
    }

    internal fun consumeKernelRebuildRequired(): Boolean {
        val required = mKernelRebuildRequired
        mKernelRebuildRequired = false
        return required
    }

    override val renderIsSurface: Boolean
        get() = renderView()?.getView() is SurfaceView

    override fun factoryRenderType(): Int = if (renderViewFactory() is EngineTextureRenderViewFactory) 0 else 1

    /**
     * 当前渲染视图与「配置期望的渲染类型」是否不符。
     * 与 [needsRenderRebuild] 的区别：基准是配置值而非渲染视图工厂——音乐页会把工厂改成
     * Texture，用工厂作基准会在退出音乐页时误判为渲染类型变更。
     */
    public fun isSurfaceRenderMismatch(configRenderType: Int): Boolean {
        val render = renderView() ?: return false
        return (configRenderType == 1) != (render.getView() is SurfaceView)
    }

    /**
     * 把渲染视图还原成「配置期望的渲染类型」。
     *
     * 与 [ensureRenderViewMatchesConfig] 的区别：[ensureRenderViewMatchesConfig] 以渲染视图工厂为
     * 基准，而音乐页的 [switchRenderToTexture] 会把工厂改成 Texture，退出音乐页时按工厂还原等于
     * 又建一个 TextureView，随后 `alignInstanceConfigOnTakeover` 会据此误判成渲染类型变更并重建内核。
     */
    internal fun alignRenderViewToConfig(configRenderType: Int) {
        val mismatch = isSurfaceRenderMismatch(configRenderType)
        PlayerLog.i(
            "echo-render-align: config=$configRenderType" +
                " view=" + (
                    if (renderView() == null) {
                        "null"
                    } else if (renderIsSurface) {
                        "surface"
                    } else {
                        "texture"
                    }
                ) +
                " mismatch=$mismatch kernel=" + (mMediaPlayer != null),
        )
        if (renderView() == null || mMediaPlayer == null) {
            addDisplay()
            return
        }
        if (!mismatch) return
        setRenderViewFactory(
            if (configRenderType == 1) {
                EngineSurfaceRenderViewFactory.create()
            } else {
                EngineTextureRenderViewFactory.create()
            },
        )
        addDisplay()
    }

    public fun switchRenderToTexture() {
        setRenderViewFactory(EngineTextureRenderViewFactory.create())
        addDisplay()
    }

    public fun rebuildRenderView(renderType: Int) {
        PlayerLog.i("echo-render-rebuild: type=$renderType")
        setRenderViewFactory(
            if (renderType == 1) {
                EngineSurfaceRenderViewFactory.create()
            } else {
                EngineTextureRenderViewFactory.create()
            },
        )
        addDisplay()
        renderView()?.let { render ->
            render.setScaleType(mCurrentScreenScaleType)
            if (mVideoSize[0] > 0 && mVideoSize[1] > 0) {
                render.setVideoSize(mVideoSize[0], mVideoSize[1])
            }
        }
    }

    public fun ensureRenderViewMatchesConfig() {
        // 内核已释放时渲染视图为 null，此时正是需要按配置重建视图的时机，不能因为没内核就跳过。
        if (renderView() == null || mMediaPlayer == null) {
            addDisplay()
            return
        }
        val expectedSurface = renderViewFactory() !is EngineTextureRenderViewFactory
        if (expectedSurface == renderIsSurface) return
        addDisplay()
    }

    override fun addDisplay() {
        super.addDisplay()
        val render = renderView()
        if (render is TextureRenderHost) {
            render.setOnSurfaceReadyListener { pushRenderOutputResolution() }
        }
    }

    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        super.onLayout(changed, left, top, right, bottom)
        pushRenderOutputResolution()
    }

    override fun onVideoSizeReported(
        width: Int,
        height: Int,
    ) {
        pushRenderOutputResolution()
    }

    private fun pushRenderOutputResolution() {
        val player = exoPlayer ?: return
        if (renderView() == null || renderIsSurface) return
        val width = mVideoSize[0]
        val height = mVideoSize[1]
        if (width <= 0 || height <= 0) return
        val render = renderView()
        if (render is TextureRenderHost) {
            render.setOutputSize(width, height)
        }
        player.notifyVideoOutputResolution(width, height)
    }

    public fun setArtwork(url: String?) {
        if (url.isNullOrEmpty()) {
            clearArtwork()
            return
        }
        var view = artworkView
        if (view == null) {
            view = ImageView(context)
            view.setBackgroundColor(Color.BLACK)
            view.scaleType = ImageView.ScaleType.FIT_CENTER
            view.isClickable = false
            view.isFocusable = false
            val index = if (renderView() == null) 0 else Math.min(1, mPlayerContainer.childCount)
            mPlayerContainer.addView(
                view,
                index,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                ),
            )
            artworkView = view
        }
        view.visibility = VISIBLE
        cancelArtworkRequest()
        artworkDisposable = PlayerEnv.artworkLoader?.load(url, view)
    }

    public fun clearArtwork() {
        cancelArtworkRequest()
        artworkView?.visibility = GONE
        artworkView?.setImageDrawable(null)
    }

    private fun cancelArtworkRequest() {
        artworkDisposable?.dispose()
        artworkDisposable = null
    }

    public fun isPortraitVideo(): Boolean = VideoOrientation.isPortrait(mVideoSize[0], mVideoSize[1])

    public fun clearVideoFrame() {
        val player = mMediaPlayer
        if (player is ExoPlayer) player.stopForFrameClear() else player?.stop()
        showFrameCover()
    }

    internal fun coverVideoFrame() {
        showFrameCover()
    }

    private fun showFrameCover() {
        var cover = frameCover
        if (cover == null) {
            cover = View(context)
            cover.setBackgroundColor(Color.BLACK)
            mPlayerContainer.addView(
                cover,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                ),
            )
            frameCover = cover
        }
        cover.visibility = VISIBLE
        bringControllerToFront()
    }

    internal fun showVideoFrame() {
        hideVideoFrameCover()
        clearArtwork()
    }

    internal fun hideVideoFrameCover() {
        frameCover?.visibility = GONE
    }

    internal fun isVideoFrameCleared(): Boolean = frameCover?.visibility == VISIBLE

    override fun seekTo(pos: Long) {
        super.seekTo(pos)
        if (!haveDanmu() || danmuClockMs <= 0) return
        val delta = pos - danmuClockMs
        if (delta in 0..DANMU_SMALL_SEEK_MS) {
            startDanmuCatchUp()
        } else {
            hideAndSeekDanmu(pos)
        }
    }

    private fun startDanmuCatchUp() {
        danmuCatchUp = true
    }

    private fun hideAndSeekDanmu(pos: Long) {
        val view = danmuView ?: return
        danmuCatchUp = false
        view.animate().cancel()
        view.alpha = 0f
        view.seekTo(pos)
        danmuFadeInRunnable?.let { danmuClockHandler.removeCallbacks(it) }
        val fadeIn =
            Runnable {
                view
                    .animate()
                    .alpha(1f)
                    .setDuration(DANMU_SEEK_FADE_IN_MS)
                    .withEndAction { view.alpha = 1f }
                    .start()
            }
        danmuFadeInRunnable = fadeIn
        danmuClockHandler.postDelayed(fadeIn, DANMU_SEEK_FADE_IN_DELAY_MS)
    }

    override fun resume() {
        super.resume()
        if (haveDanmu()) danmuView?.resume()
    }

    override fun start() {
        super.start()
        if (haveDanmu()) danmuView?.resume()
    }

    internal override fun setHostPlaybackSuspended(suspended: Boolean): Boolean {
        val wasRequested = super.setHostPlaybackSuspended(suspended)
        if (haveDanmu()) {
            if (suspended) {
                danmuView?.pause()
            } else if (wasRequested) {
                danmuView?.resume()
            }
        }
        return wasRequested
    }

    override fun pause() {
        super.pause()
        if (haveDanmu()) danmuView?.pause()
    }

    override fun release() {
        super.release()
        mTrackMemoryKey = ""
        stopDanmuClock()
        if (haveDanmu()) danmuView?.release()
    }

    private fun haveDanmu(): Boolean = danmuView?.isPrepared == true

    public fun setDanmuView(view: DanmakuView?) {
        removeStaleDanmuViews(view)
        danmuView = view
        danmuView?.setCallback(this)
        if (view == null) {
            stopDanmuClock()
        } else {
            attachDanmuViewIntoContainer(view)
            startDanmuClock()
        }
    }

    private fun removeStaleDanmuViews(keep: DanmakuView?) {
        for (i in mPlayerContainer.childCount - 1 downTo 0) {
            val child = mPlayerContainer.getChildAt(i)
            if (child is DanmakuView && child !== keep) {
                mPlayerContainer.removeViewAt(i)
            }
        }
    }

    private fun attachDanmuViewIntoContainer(view: DanmakuView) {
        val host = mVideoController?.controllerView()
        val hostIndex =
            if (host != null && host.parent === mPlayerContainer) {
                mPlayerContainer.indexOfChild(host)
            } else {
                -1
            }
        if (view.parent === mPlayerContainer) {
            val currentIndex = mPlayerContainer.indexOfChild(view)
            if (hostIndex < 0 || currentIndex < hostIndex) return
            mPlayerContainer.removeView(view)
            mPlayerContainer.addView(
                view,
                hostIndex,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
            return
        }
        (view.parent as? ViewGroup)?.removeView(view)
        val index = if (hostIndex >= 0) hostIndex else mPlayerContainer.childCount
        mPlayerContainer.addView(
            view,
            index,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    public fun startDanmuClock() {
        if (danmuClockRunning) return
        danmuClockRunning = true
        PlayerLog.i("echo-danmu-clock start prepared=${danmuView?.isPrepared}")
        danmuClockChoreographer.removeFrameCallback(danmuClockTick)
        danmuClockChoreographer.postFrameCallback(danmuClockTick)
    }

    public fun stopDanmuClock() {
        if (danmuClockRunning) PlayerLog.i("echo-danmu-clock stop")
        danmuClockRunning = false
        danmuCatchUp = false
        danmuClockMs = DANMU_CLOCK_UNAVAILABLE_MS
        danmuClockChoreographer.removeFrameCallback(danmuClockTick)
        danmuFadeInRunnable?.let { danmuClockHandler.removeCallbacks(it) }
    }

    public fun getDanmuView(): DanmakuView? = danmuView

    override fun prepared() {
        danmuClockHandler.post {
            val view = danmuView ?: return@post
            if (isPlaying && view.isPrepared) {
                startDanmuClock()
                view.start(currentPosition)
            }
        }
    }

    override fun updateTimer(timer: DanmakuTimer?) {
        val t = timer ?: return
        if (!danmuClockRunning) return
        val position = danmuClockMs
        if (position == DANMU_CLOCK_UNAVAILABLE_MS) return
        if (!danmuCatchUp) {
            t.update(position)
            return
        }
        val current = t.currMillisecond
        val diff = position - current
        if (abs(diff) <= DANMU_CATCH_UP_DONE_MS) {
            danmuCatchUp = false
            t.update(position)
            return
        }
        val step = maxOf(DANMU_CATCH_UP_MIN_STEP_MS, abs(diff) / DANMU_CATCH_UP_FRAMES)
        t.update(if (diff > 0) current + step else current - step)
    }

    override fun danmakuShown(danmaku: BaseDanmaku?) {
    }

    override fun drawingFinished() {
    }
}
