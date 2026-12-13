package com.miniocean404.sdk.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.view.Gravity
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import com.miniocean404.sdk.player.ExoPlayer
import com.miniocean404.sdk.player.KernelPlayer
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.TrackInfoBean
import com.miniocean404.sdk.player.VideoCodecObserver
import com.miniocean404.sdk.player.ZeroStartGate
import com.miniocean404.sdk.player.host.AudioFocusTarget
import com.miniocean404.sdk.player.host.EngineSurfaceRenderViewFactory
import com.miniocean404.sdk.player.host.EngineTextureRenderViewFactory
import com.miniocean404.sdk.player.host.PlayerAudioFocus
import com.miniocean404.sdk.player.host.PlayerRenderView
import com.miniocean404.sdk.player.host.PlayerRenderViewFactory
import com.miniocean404.sdk.player.state.PlayState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlin.jvm.Volatile

public open class AppPlayerView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: android.util.AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : FrameLayout(context, attrs, defStyleAttr) {
        public interface ProgressSink {
            public fun saveProgress(
                url: String?,
                progress: Long,
            )

            public suspend fun getSavedProgress(url: String?): Long
        }

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        private var startPlaySeq = 0
        private var hostPlaybackSuspended = false

        protected var mMediaPlayer: KernelPlayer? = null

        protected var mProgressSink: ProgressSink? = null

        protected val mPlayerContainer: FrameLayout = FrameLayout(context)

        protected var mRenderView: PlayerRenderView? = null

        private var renderScale = 1f
        private var renderOffsetX = 0f
        private var renderOffsetY = 0f

        protected var mRenderViewFactory: PlayerRenderViewFactory =
            if (PlayerKv.get(PlayerKvKeys.PLAY_RENDER, 1) == 1) {
                EngineSurfaceRenderViewFactory.create()
            } else {
                EngineTextureRenderViewFactory.create()
            }

        protected var mCurrentScreenScaleType: Int = SCREEN_SCALE_DEFAULT

        protected var mVideoSize: IntArray = intArrayOf(0, 0)

        protected var mUrl: String? = null

        @Volatile
        protected var mContentGen: Int = 0

        protected var mProgressKey: String? = null

        protected var mHeaders: Map<String, String>? = null

        protected var mCurrentPosition: Long = 0L

        private val mZeroStartKeys = LinkedHashSet<String>()

        private var mLastReportedPlayState = PlayState.IDLE

        private val _playStateFlow = MutableSharedFlow<PlayState>(extraBufferCapacity = PLAY_STATE_FLOW_BUFFER)

        public val playStateFlow: SharedFlow<PlayState> = _playStateFlow

        protected var mCurrentPlayerState: Int = PLAYER_NORMAL

        protected var mEnableAudioFocus: Boolean = true

        private var mAudioFocusHelper: PlayerAudioFocus? = null

        private val audioFocusTarget =
            object : AudioFocusTarget {
                override fun isPlaybackPlaying(): Boolean = isPlaying

                override fun isPlaybackMuted(): Boolean = false

                override fun startPlayback() {
                    start()
                }

                override fun pausePlayback() {
                    pause()
                }

                override fun setPlaybackVolume(volume: Float) {
                    mMediaPlayer?.setVolume(volume, volume)
                }
            }

        init {
            mPlayerContainer.setBackgroundColor(Color.BLACK)
            addView(
                mPlayerContainer,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
            mEnableAudioFocus = true
        }

        public open fun start() {
            if (isInIdleState() || isInStartAbortState()) {
                startPlay()
                return
            }
            startInPlaybackState()
        }

        protected open fun startPlay(): Boolean {
            if (showNetWarning()) {
                mMediaPlayer?.abortStart()
                dispatchPlayState(PlayState.START_ABORT)
                return false
            }
            if (mEnableAudioFocus) {
                ensureAudioFocusHelper()
                mAudioFocusHelper?.onNewPlayback()
            }
            mMediaPlayer?.release()
            mMediaPlayer = null
            initPlayer()
            addDisplay()
            val sink = mProgressSink
            val key = progressKey()
            if (sink == null) {
                applyStartPosition(key, null)
                startPrepare(false)
                return true
            }
            val seq = ++startPlaySeq
            scope.launch {
                val saved = sink.getSavedProgress(key)
                if (seq != startPlaySeq) return@launch
                applyStartPosition(key, saved)
                startPrepare(false)
            }
            return true
        }

        private fun applyStartPosition(
            key: String?,
            saved: Long?,
        ) {
            if (saved != null) mCurrentPosition = saved
            if (ZeroStartGate.consume(mZeroStartKeys, key)) {
                mCurrentPosition = 0
                PlayerLog.i("echo-zero-start apply key=" + key)
            }
        }

        protected open fun showNetWarning(): Boolean = false

        internal var videoCodecObserver: VideoCodecObserver? = null

        protected open fun initPlayer() {
            val player = createPlayer()
            val exo = player as? ExoPlayer
            exo?.setVideoCodecObserver(videoCodecObserver)
            player.setPlayerEventListener(kernelEventListener)
            mMediaPlayer = player
            setInitOptions()
            player.initPlayer()
            exo?.setHostPlaybackSuspended(hostPlaybackSuspended)
            setOptions()
        }

        protected open fun createPlayer(): KernelPlayer = ExoPlayer(context)

        protected open fun setInitOptions(): Unit = Unit

        protected open fun setOptions() {
            mMediaPlayer?.setLooping(false)
            mMediaPlayer?.setVolume(1.0f, 1.0f)
        }

        internal open fun prewarmKernel() {
            if (mMediaPlayer != null) return
            ensureAudioFocusHelper()
            initPlayer()
            addDisplay()
        }

        private fun ensureAudioFocusHelper() {
            if (mEnableAudioFocus && mAudioFocusHelper == null) {
                mAudioFocusHelper = PlayerAudioFocus(context, audioFocusTarget)
            }
        }

        protected open fun addDisplay() {
            mRenderView?.let { render ->
                mPlayerContainer.removeView(render.getView())
                mMediaPlayer?.detachVideoSurface()
                render.release()
            }
            val render = mRenderViewFactory.createRenderView(context)
            mMediaPlayer?.let { render.attachToPlayer(it) }
            mRenderView = render
            mPlayerContainer.addView(
                render.getView(),
                0,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER),
            )
            render.getView().addOnLayoutChangeListener { view, l, t, r, b, _, _, _, _ ->
                applyRenderTransform(view)
                notifyVideoRect(l, t, r - l, b - t)
            }
            render.getView().post { notifyVideoRect() }
        }

        protected fun startPrepare(reset: Boolean) {
            startPrepare(reset, false)
        }

        protected fun startPrepare(
            reset: Boolean,
            rebindRenderView: Boolean,
        ) {
            if (reset) {
                mMediaPlayer?.reset()
                setOptions()
                if (rebindRenderView) {
                    mMediaPlayer?.let { player -> mRenderView?.attachToPlayer(player) }
                }
            }
            if (prepareDataSource()) {
                mMediaPlayer?.let { player ->
                    player.setStartPosition(mCurrentPosition)
                    player.prepareAsync()
                }
                reportPlayState()
                setPlayerState(PLAYER_NORMAL)
            }
        }

        protected open fun prepareDataSource(): Boolean {
            val url = mUrl
            if (!url.isNullOrEmpty()) {
                mMediaPlayer?.setDataSource(url, mHeaders)
                return true
            }
            return false
        }

        protected fun startInPlaybackState() {
            if (mMediaPlayer?.start() != true) return
            reportPlayState()
            if (!hostPlaybackSuspended && !isMute()) {
                mAudioFocusHelper?.requestFocus()
            }
            mPlayerContainer.keepScreenOn = !hostPlaybackSuspended
        }

        internal open fun setHostPlaybackSuspended(suspended: Boolean): Boolean {
            hostPlaybackSuspended = suspended
            val player = mMediaPlayer as? ExoPlayer ?: return false
            val wasRequested = player.playbackRequested
            player.setHostPlaybackSuspended(suspended)
            reportPlayState()
            if (wasRequested && !isMute()) {
                if (suspended) mAudioFocusHelper?.abandonFocus() else mAudioFocusHelper?.requestFocus()
            }
            mPlayerContainer.keepScreenOn = !suspended && player.isPlaying
            return wasRequested
        }

        public open fun pause() {
            if (mMediaPlayer?.pause() != true) return
            reportPlayState()
            if (!isMute()) {
                mAudioFocusHelper?.abandonFocus()
            }
            mPlayerContainer.keepScreenOn = false
        }

        public open fun resume() {
            if (isInPlaybackState() && mMediaPlayer?.isPlaying == false) {
                startInPlaybackState()
            }
        }

        public open fun stopPlaybackKeepPlayer() {
            if (mMediaPlayer?.stop() != true) return
            reportPlayState()
        }

        public open fun saveCurrentProgress() {
            saveProgress()
        }

        public open fun release() {
            val hadActiveState = mLastReportedPlayState != PlayState.IDLE
            if (hadActiveState) saveProgress()
            mAudioFocusHelper?.abandonFocus()
            mAudioFocusHelper = null
            mMediaPlayer?.release()
            mMediaPlayer = null
            if (hadActiveState) {
                mRenderView?.let { render ->
                    mPlayerContainer.removeView(render.getView())
                    render.release()
                }
                mRenderView = null
                mPlayerContainer.keepScreenOn = false
                mCurrentPosition = 0
                reportPlayState()
            }
            mVideoSize[0] = 0
            mVideoSize[1] = 0
        }

        protected fun saveProgress() {
            val sink = mProgressSink ?: return
            if (!isInPlaybackState()) return
            val position = currentPosition
            if (position <= 0L) return
            PlayerLog.d("AppPlayerView", "saveProgress: " + position)
            sink.saveProgress(progressKey(), position)
        }

        internal open fun resumePositionForReplay(fallback: Long): Long {
            if (isInPlaybackState()) {
                val live = mMediaPlayer?.currentPosition ?: 0L
                if (live > 0) return live
            }
            if (mCurrentPosition > 0) return mCurrentPosition
            return fallback
        }

        protected fun progressKey(): String? = mProgressKey ?: mUrl

        protected fun isInPlaybackState(): Boolean = mMediaPlayer?.playState?.isInPlaybackState == true

        protected fun isInIdleState(): Boolean = (mMediaPlayer?.playState ?: PlayState.IDLE) == PlayState.IDLE

        private fun isInStartAbortState(): Boolean = mMediaPlayer?.playState == PlayState.START_ABORT

        private val kernelEventListener =
            object : KernelPlayer.Listener {
                override fun onPrepared() {
                    val player = mMediaPlayer ?: return
                    if (mCurrentPosition > 0 && !player.isStartPositionApplied()) {
                        player.seekTo(mCurrentPosition)
                    }
                    dispatchPlayState(PlayState.PREPARED)
                    if (!hostPlaybackSuspended && player.isPlaying && !isMute()) {
                        mAudioFocusHelper?.requestFocus()
                    }
                }

                override fun onKernelPlayStateChanged() {
                    reportPlayState()
                }

                override fun onInfo(
                    what: Int,
                    extra: Int,
                ) {
                    when (what) {
                        KernelPlayer.MEDIA_INFO_BUFFERING_START -> {
                            reportPlayState()
                        }

                        KernelPlayer.MEDIA_INFO_BUFFERING_END -> {
                            reportPlayState()
                        }

                        KernelPlayer.MEDIA_INFO_RENDERING_START -> {
                            reportPlayState()
                            if (mMediaPlayer?.playState == PlayState.PLAYING) {
                                mPlayerContainer.keepScreenOn = true
                            }
                        }

                        KernelPlayer.MEDIA_INFO_VIDEO_ROTATION_CHANGED -> {
                            mRenderView?.setVideoRotation(extra)
                        }
                    }
                }

                override fun onError() {
                    mPlayerContainer.keepScreenOn = false
                    reportPlayState()
                }

                override fun onCompletion() {
                    mPlayerContainer.keepScreenOn = false
                    mCurrentPosition = 0
                    mProgressSink?.saveProgress(progressKey(), 0L)
                    reportPlayState()
                }

                override fun onVideoSizeChanged(
                    width: Int,
                    height: Int,
                ) {
                    mVideoSize[0] = width
                    mVideoSize[1] = height
                    onVideoSizeReported(width, height)
                    mVideoController?.onVideoSizeChanged(width, height)
                    mRenderView?.let { render ->
                        render.setScaleType(mCurrentScreenScaleType)
                        render.setVideoSize(width, height)
                    }
                }
            }

        protected open fun onVideoSizeReported(
            width: Int,
            height: Int,
        ): Unit = Unit

        @get:JvmName("getMediaPlayer")
        public val mediaPlayer: KernelPlayer?
            get() = mMediaPlayer

        public open val duration: Long
            get() = if (isInPlaybackState()) mMediaPlayer?.duration ?: 0L else 0L

        public open val currentPosition: Long
            get() {
                if (isInPlaybackState()) {
                    mCurrentPosition = mMediaPlayer?.currentPosition ?: 0L
                    return mCurrentPosition
                }
                return 0
            }

        public open fun seekTo(pos: Long) {
            if (isInPlaybackState()) {
                mMediaPlayer?.seekTo(pos)
            }
        }

        public open fun selectTrack(track: TrackInfoBean) {
            mMediaPlayer?.setTrack(track)
            reportPlayState()
        }

        public open val isPlaying: Boolean
            get() = isInPlaybackState() && mMediaPlayer?.isPlaying == true

        public val bufferedPercentage: Int
            get() = mMediaPlayer?.bufferedPercentage ?: 0

        public open val tcpSpeed: Long
            get() = mMediaPlayer?.tcpSpeed ?: 0L

        public open fun setSpeed(speed: Float) {
            if (isInPlaybackState()) mMediaPlayer?.setSpeed(speed)
        }

        public open val speed: Float
            get() = if (isInPlaybackState()) mMediaPlayer?.speed ?: 1f else 1f

        internal open fun isMute(): Boolean = false

        public open fun setUrl(url: String) {
            setUrl(url, null)
        }

        public open fun setUrl(
            url: String,
            headers: Map<String, String>?,
        ) {
            mUrl = url
            mHeaders = headers
            mContentGen++
            mVideoSize[0] = 0
            mVideoSize[1] = 0
            mVideoController?.onVideoSizeCleared()
        }

        /** 当前已下发给播放器的地址，用于判断播放器是否已完成内容切换。 */
        public val currentUrl: String?
            get() = mUrl

        public val contentGen: Int
            get() = mContentGen

        public open fun forgetVideoSize() {
            mVideoSize[0] = 0
            mVideoSize[1] = 0
        }

        internal open fun setProgressKey(key: String?) {
            mProgressKey = key
        }

        internal fun markZeroStartKeys(keys: List<String>) {
            if (ZeroStartGate.mark(mZeroStartKeys, keys)) {
                PlayerLog.i("echo-zero-start mark n=" + keys.size + " pending=" + mZeroStartKeys.size)
            }
        }

        internal open fun setProgressSink(sink: ProgressSink?) {
            mProgressSink = sink
        }

        internal open fun skipPositionWhenPlay(position: Int) {
            mCurrentPosition = position.toLong()
        }

        public open fun replay(resetPosition: Boolean) {
            val zeroStart = ZeroStartGate.consume(mZeroStartKeys, progressKey())
            if (zeroStart) {
                PlayerLog.i("echo-zero-start apply key=" + progressKey())
            }
            if (resetPosition || zeroStart) {
                mCurrentPosition = 0
            }
            val player = mMediaPlayer
            if (player == null) {
                PlayerLog.i("replay() called without kernel, fallback to start()")
                start()
                return
            }
            if (mEnableAudioFocus) {
                mAudioFocusHelper?.onNewPlayback()
            }
            player.resetTrackSelection()
            if (player.keepRenderViewOnReset()) {
                player.reset()
                setOptions()
                player.setOptions()
                startPrepare(false)
            } else {
                startPrepare(true, true)
            }
        }

        internal open fun factoryRenderType(): Int = if (mRenderViewFactory is EngineTextureRenderViewFactory) 0 else 1

        public open fun setRenderViewFactory(factory: PlayerRenderViewFactory) {
            mRenderViewFactory = factory
        }

        internal open fun needsRenderRebuild(targetRenderType: Int): Boolean {
            val render = mRenderView ?: return false
            return (targetRenderType == 1) != (render.getView() is SurfaceView)
        }

        public open fun setScreenScaleType(screenScaleType: Int) {
            mCurrentScreenScaleType = screenScaleType
            mRenderView?.setScaleType(screenScaleType)
        }

        public open val videoSize: IntArray
            get() = mVideoSize

        internal fun getCurrentPlayerState(): Int = mCurrentPlayerState

        @Suppress("UNUSED_PARAMETER")
        internal open fun setMute(isMute: Boolean) = Unit

        private fun dispatchPlayState(playState: PlayState) {
            mLastReportedPlayState = playState
            mVideoController?.setPlayState(playState)
            if (!_playStateFlow.tryEmit(playState)) {
                PlayerLog.e("echo-player playState-flow-drop: " + playState)
            }
        }

        private fun reportPlayState() {
            val state = mMediaPlayer?.playState ?: PlayState.IDLE
            if (state == mLastReportedPlayState) return
            dispatchPlayState(state)
        }

        protected fun setPlayerState(playerState: Int) {
            mCurrentPlayerState = playerState
            mVideoController?.setPlayerState(playerState)
        }

        public interface VideoControllerHost {
            public fun setPlayState(playState: PlayState)

            public fun setPlayerState(playerState: Int)

            public fun onVideoSizeChanged(
                width: Int,
                height: Int,
            )

            public fun onVideoSizeCleared()

            public fun startProgress()

            /**
             * 控制器挂载到播放器容器上的 View。
             *
             * 默认返回控制器自身（直播等仍以 View 实现的控制器无需覆写）；
             * 纯 Compose 控制器本身不是 View，应覆写此方法返回其 ComposeView 宿主。
             */
            public fun controllerView(): View? = this as? View

            public fun onVideoRectChanged(
                left: Int,
                top: Int,
                width: Int,
                height: Int,
            ): Unit = Unit
        }

        protected var mVideoController: VideoControllerHost? = null

        public open val videoController: VideoControllerHost?
            get() = mVideoController

        public open fun setVideoController(controller: VideoControllerHost?) {
            val old = mVideoController
            old?.controllerView()?.let { mPlayerContainer.removeView(it) }
            mVideoController = controller
            lastVideoRect = null
            if (controller != null) {
                controller.controllerView()?.let { attach ->
                    mPlayerContainer.addView(
                        attach,
                        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
                    )
                }
                val state = mMediaPlayer?.playState ?: PlayState.IDLE
                controller.setPlayState(state)
                controller.setPlayerState(mCurrentPlayerState)
                if (state != PlayState.IDLE && state != PlayState.ERROR) {
                    controller.startProgress()
                }
                notifyVideoRect()
            }
        }

        private var lastVideoRect: IntArray? = null

        override fun onLayout(
            changed: Boolean,
            left: Int,
            top: Int,
            right: Int,
            bottom: Int,
        ) {
            super.onLayout(changed, left, top, right, bottom)
            notifyVideoRect()
        }

        private fun notifyVideoRect() {
            val view = mRenderView?.getView() ?: return
            notifyVideoRect(view.left, view.top, view.width, view.height)
        }

        private fun notifyVideoRect(
            left: Int,
            top: Int,
            width: Int,
            height: Int,
        ) {
            val controller = mVideoController ?: return
            if (width <= 0 || height <= 0) return
            val rect = intArrayOf(left, top, width, height)
            if (rect.contentEquals(lastVideoRect)) return
            lastVideoRect = rect
            PlayerLog.i("echo-render-rect:" + left + "," + top + ":" + width + "x" + height)
            controller.onVideoRectChanged(left, top, width, height)
        }

        internal open fun releaseController(): VideoControllerHost? {
            val old = mVideoController
            setVideoController(null)
            return old
        }

        internal open fun isFullScreen(): Boolean = false

        public open fun togglePlay() {
            if (isPlaying) pause() else start()
        }

        internal open fun doScreenShot(): Bitmap? = mRenderView?.doScreenShot()

        public val hasVideoOutput: Boolean
            get() =
                mRenderView != null && mVideoSize[0] > 0 && mVideoSize[1] > 0 &&
                    (isInPlaybackState() || mMediaPlayer?.playState == PlayState.COMPLETED)

        /** Copies the current video buffer without the controls, subtitles or other window content. */
        public suspend fun captureVideoFrame(): Bitmap =
            withContext(Dispatchers.Main.immediate) {
                val windowFlags = hostActivity()?.window?.attributes?.flags ?: 0
                if (windowFlags and WindowManager.LayoutParams.FLAG_SECURE != 0) {
                    throw IOException("The playback window is protected")
                }
                if (!hasVideoOutput) throw IOException("No decoded video frame is available")
                val render = mRenderView ?: throw IOException("The video renderer is detached")
                val view = render.getView()
                val rotation = view.rotation
                val frame =
                    if (view is SurfaceView) {
                        view.copyVideoBuffer()
                    } else {
                        render.doScreenShot() ?: throw IOException("The video texture has no frame")
                    }
                if (rotation % 360f == 0f) return@withContext frame
                try {
                    val matrix = Matrix().apply { setRotate(rotation) }
                    Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height, matrix, true)
                } finally {
                    frame.recycle()
                }
            }

        private suspend fun SurfaceView.copyVideoBuffer(): Bitmap {
            if (!holder.surface.isValid || width <= 0 || height <= 0) {
                throw IOException("The video surface is unavailable")
            }
            val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            return suspendCancellableCoroutine { reply ->
                try {
                    PixelCopy.request(this, frame, { status ->
                        if (status == PixelCopy.SUCCESS) {
                            reply.resume(frame) { _, unclaimedFrame, _ -> unclaimedFrame.recycle() }
                        } else {
                            frame.recycle()
                            reply.resumeWithException(IOException("PixelCopy could not read the video frame (status $status)"))
                        }
                    }, Handler(Looper.getMainLooper()))
                } catch (invalidSurface: IllegalArgumentException) {
                    frame.recycle()
                    reply.resumeWithException(IOException("The video surface changed before capture", invalidSurface))
                }
            }
        }

        internal open fun onBackPressed(): Boolean = false

        internal open fun attachContainerTo(host: ViewGroup?) {
            if (host == null) return
            val parent = mPlayerContainer.parent as? ViewGroup
            if (parent === host) return
            mMediaPlayer?.detachVideoSurface()
            parent?.removeView(mPlayerContainer)
            val lp =
                mPlayerContainer.layoutParams ?: LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.MATCH_PARENT,
                )
            host.addView(mPlayerContainer, 0, lp)
        }

        internal open fun detachContainerFromHost() {
            val parent = mPlayerContainer.parent as? ViewGroup
            if (parent == null || parent === this) return
            mMediaPlayer?.detachVideoSurface()
            parent.removeView(mPlayerContainer)
            addView(
                mPlayerContainer,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
        }

        public open fun isContainerAttachedTo(host: ViewGroup?): Boolean = host != null && mPlayerContainer.parent === host

        public open fun playerContainer(): FrameLayout = mPlayerContainer

        internal open fun bringControllerToFront() {
            mVideoController?.controllerView()?.bringToFront()
        }

        public fun hostActivity(): Activity? = scanForActivity(context)

        private fun scanForActivity(context: Context?): Activity? {
            if (context == null) return null
            if (context is Activity) return context
            if (context is ContextWrapper) return scanForActivity(context.baseContext)
            return null
        }

        public open val renderIsSurface: Boolean
            get() = mRenderView?.getView() is SurfaceView

        /** Offset in player coordinates, with the player origin as the scale pivot. */
        public fun setRenderTransform(
            scale: Float,
            offsetX: Float,
            offsetY: Float,
        ) {
            if (renderScale == scale && renderOffsetX == offsetX && renderOffsetY == offsetY) return
            renderScale = scale
            renderOffsetX = offsetX
            renderOffsetY = offsetY
            mRenderView?.getView()?.let(::applyRenderTransform)
        }

        private fun applyRenderTransform(view: View) {
            view.pivotX = 0f
            view.pivotY = 0f
            view.scaleX = renderScale
            view.scaleY = renderScale
            view.translationX = renderOffsetX + view.left * (renderScale - 1f)
            view.translationY = renderOffsetY + view.top * (renderScale - 1f)
        }

        protected fun renderView(): PlayerRenderView? = mRenderView

        protected fun renderViewFactory(): PlayerRenderViewFactory = mRenderViewFactory

        override fun onSaveInstanceState(): Parcelable? {
            saveProgress()
            return super.onSaveInstanceState()
        }

        public companion object {
            public const val SCREEN_SCALE_DEFAULT: Int = 0
            public const val SCREEN_SCALE_16_9: Int = 1
            public const val SCREEN_SCALE_4_3: Int = 2
            public const val SCREEN_SCALE_MATCH_PARENT: Int = 3
            public const val SCREEN_SCALE_ORIGINAL: Int = 4
            public const val SCREEN_SCALE_CENTER_CROP: Int = 5

            public const val PLAYER_NORMAL: Int = 10
            public const val PLAYER_FULL_SCREEN: Int = 11
            internal const val PLAYER_TINY_SCREEN = 12

            private const val PLAY_STATE_FLOW_BUFFER = 8
        }
    }
