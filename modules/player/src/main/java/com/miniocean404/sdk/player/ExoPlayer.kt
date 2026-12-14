package com.miniocean404.sdk.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import androidx.media3.common.Effect
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.effect.PictureEffects
import com.miniocean404.sdk.player.engine.AudioCodecChoice
import com.miniocean404.sdk.player.engine.CodecPreferences
import com.miniocean404.sdk.player.engine.PlayerEngine
import com.miniocean404.sdk.player.engine.PlayerEngineConfig
import com.miniocean404.sdk.player.state.PlayState
import com.miniocean404.sdk.player.state.PlaybackStateMachine
import com.miniocean404.sdk.player.state.deriveKernelPlayState
import kotlinx.coroutines.flow.StateFlow

public class ExoPlayer(
    context: Context,
) : KernelPlayer() {
    private val appContext: Context = context.applicationContext

    private var engine: PlayerEngine? = null

    internal val stateMachine = PlaybackStateMachine()

    private val mainHandler = Handler(Looper.getMainLooper())

    override val playState: PlayState
        get() = stateMachine.currentState

    override val stateFlow: StateFlow<PlayState>
        get() = stateMachine.state

    private var onCuesListener: OnCuesListener? = null

    private var useDiskCacheFlag = false

    private var videoCodecObserver: VideoCodecObserver? = null

    internal fun setVideoCodecObserver(observer: VideoCodecObserver?) {
        videoCodecObserver = observer
    }

    private var contentKeyValue = ""

    private var awaitingPrepared = false

    private var pendingSpeed: Float? = null

    override fun initPlayer() {
        val config =
            PlayerEngineConfig(
                bufferTimes = bufferTimes(),
                tunnelingRequested = PlayerKv.get(PlayerKvKeys.PLAY_TUNNEL, false),
                surfaceRender = PlayerKv.get(PlayerKvKeys.PLAY_RENDER, 1) == 1,
                preferAac = PlayerKv.get(PlayerKvKeys.PLAY_PREFER_AAC, false),
                dynamicScheduling =
                    PlayerKv.get(
                        PlayerKvKeys.EXO_VIDEO_DYNAMIC_SCHEDULING,
                        PlayerKvKeys.EXO_VIDEO_DYNAMIC_SCHEDULING_DEFAULT,
                    ),
                playbackLooper = if (PreloadManagerHolder.enabled()) PreloadManagerHolder.preloadLooper() else null,
                preloadTargetChecker = { url, headers -> PreloadManagerHolder.isPreloadTargetUrl(url, headers) },
                playCacheEnabled = { PlayerKv.get(PlayerKvKeys.PLAY_CACHE, false) },
                videoCodecObserver = videoCodecObserver,
            )
        val newEngine = PlayerEngine(appContext, config)
        engine = newEngine
        newEngine.setUseDiskCache(useDiskCacheFlag)
        newEngine.setContentKey(contentKeyValue)
        pendingSpeed?.let { newEngine.setSpeed(it) }
        newEngine.videoSizeListener =
            PlayerEngine.VideoSizeListener { width, height, rotation ->
                mPlayerEventListener?.onVideoSizeChanged(width, height)
                if (rotation > 0) {
                    mPlayerEventListener?.onInfo(MEDIA_INFO_VIDEO_ROTATION_CHANGED, rotation)
                }
            }
        newEngine.playbackStateListener = { state -> dispatchPlaybackState(state) }
        newEngine.kernelSignalListener = { dispatchKernelSignal() }
        newEngine.retryAsHlsListener = { awaitingPrepared = true }
        newEngine.addErrorListener { _, _ ->
            stateMachine.onError()
            mPlayerEventListener?.onError()
        }
        newEngine.setOnCuesListener { cues -> onCuesListener?.onCues(cues) }
        PlayerLog.i("echo-m7b-engine-bridge-ready")
    }

    override fun setDataSource(
        path: String,
        headers: Map<String, String>?,
    ) {
        stateMachine.onContentReplaced()
        engine?.setDataSource(path, headers, PlayerKv.get(PlayerKvKeys.PLAYER_IS_LIVE, false))
    }

    override fun prepareAsync() {
        val current = engine ?: return
        PictureEffects.onPrepare(this, current.isTunnelingEnabled)
        current.setStartPosition(startPosition)
        if (!current.prepare()) return
        awaitingPrepared = true
        stateMachine.onPrepareRequested()
        markStartPositionApplied()
    }

    override fun start(): Boolean {
        val current = engine ?: return false
        if (!stateMachine.currentState.isInPlaybackState) return false
        current.start()
        if (current.kernelPlayWhenReady) stateMachine.onPlayRequested()
        return true
    }

    internal val playbackRequested: Boolean
        get() = (playState.isInPlaybackState || playState == PlayState.PREPARING) && engine?.playbackRequested == true

    internal fun setHostPlaybackSuspended(suspended: Boolean) {
        engine?.setHostPlaybackSuspended(suspended)
    }

    override fun pause(): Boolean {
        val current = engine ?: return false
        if (!playbackRequested) return false
        current.pause()
        if (!awaitingPrepared) stateMachine.onPauseRequested()
        return true
    }

    override fun stop(): Boolean {
        val current = engine ?: return false
        if (stateMachine.currentState == PlayState.PAUSED) return false
        current.stop()
        stateMachine.onStopRequested()
        return true
    }

    override fun abortStart() {
        stateMachine.onStartAborted()
    }

    internal fun stopForFrameClear() {
        engine?.stop()
    }

    override fun reset() {
        awaitingPrepared = false
        engine?.reset()
        stateMachine.onReset()
    }

    override fun release() {
        PictureEffects.onPlayerReleased(this)
        engine?.release()
        engine = null
        awaitingPrepared = false
        stateMachine.onReset()
    }

    override fun keepRenderViewOnReset(): Boolean = true

    override fun resetTrackSelection() {
        engine?.resetTrackSelection()
    }

    override fun seekTo(time: Long) {
        if (stateMachine.currentState == PlayState.PAUSED) {
            stateMachine.onSeekWhilePaused()
        }
        engine?.seekTo(time)
    }

    override val isPlaying: Boolean get() = engine?.isPlaying ?: false

    override val currentPosition: Long get() = engine?.currentPosition ?: 0L

    override val duration: Long get() = engine?.duration ?: 0L

    override val bufferedPercentage: Int get() = engine?.bufferedPercentage ?: 0

    override val tcpSpeed: Long get() = engine?.tcpSpeed ?: 0L

    override val speed: Float get() = engine?.speed ?: pendingSpeed ?: 1f

    override fun setSpeed(speed: Float) {
        pendingSpeed = speed
        engine?.setSpeed(speed)
    }

    override fun setSurface(surface: Surface?) {
        engine?.setVideoSurface(surface)
    }

    override fun setDisplay(holder: SurfaceHolder?) {
        engine?.setDisplay(holder)
    }

    override fun clearDisplay() {
        engine?.clearVideoOutput()
    }

    override fun detachVideoSurface() {
        engine?.detachVideoSurface()
    }

    override fun setVolume(
        leftVolume: Float,
        rightVolume: Float,
    ) {
        engine?.setVolume(leftVolume, rightVolume)
    }

    override fun setLooping(isLooping: Boolean) {
        engine?.setLooping(isLooping)
    }

    override fun setOptions() {
        engine?.setOptions()
    }

    private fun dispatchPlaybackState(state: Int) {
        if (awaitingPrepared) {
            if (state == Player.STATE_READY) {
                awaitingPrepared = false
                stateMachine.onPrepared()
                if (engine?.kernelPlayWhenReady == true) {
                    stateMachine.onRenderingStart()
                } else {
                    stateMachine.onPauseRequested()
                }
                val listener = mPlayerEventListener ?: return
                listener.onPrepared()
                listener.onInfo(MEDIA_INFO_RENDERING_START, 0)
            }
            return
        }
        when (state) {
            Player.STATE_BUFFERING -> {
                stateMachine.onBufferingStart()
                mPlayerEventListener?.onInfo(MEDIA_INFO_BUFFERING_START, engine?.bufferedPercentage ?: 0)
            }

            Player.STATE_READY -> {
                stateMachine.onBufferingEnd(engine?.kernelIsPlaying == true)
                mPlayerEventListener?.onInfo(MEDIA_INFO_BUFFERING_END, engine?.bufferedPercentage ?: 0)
            }

            Player.STATE_ENDED -> {
                stateMachine.onCompletion()
                mPlayerEventListener?.onCompletion()
            }
        }
    }

    private fun dispatchKernelSignal() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            alignKernelPlayState()
        } else {
            mainHandler.post { alignKernelPlayState() }
        }
    }

    private fun alignKernelPlayState() {
        if (awaitingPrepared) return
        when (stateMachine.currentState) {
            PlayState.IDLE, PlayState.START_ABORT, PlayState.ERROR -> return
            else -> Unit
        }
        val current = engine ?: return
        val next =
            deriveKernelPlayState(
                current.kernelPlayback,
                current.kernelPlayWhenReady,
                current.kernelIsPlaying,
                current.kernelSuppressed,
            ) ?: return
        if (stateMachine.alignWithKernel(next)) {
            mPlayerEventListener?.onKernelPlayStateChanged()
        }
    }

    public fun setContentKey(key: String?) {
        contentKeyValue = key ?: ""
        engine?.setContentKey(contentKeyValue)
    }

    internal fun setUseDiskCache(enabled: Boolean) {
        useDiskCacheFlag = enabled
        engine?.setUseDiskCache(enabled)
    }

    internal fun notifyVideoOutputResolution(
        width: Int,
        height: Int,
    ) {
        engine?.notifyVideoOutputResolution(width, height)
    }

    internal fun redrawVideoFrame() {
        engine?.redrawVideoFrame()
    }

    public fun applyVideoEffects(effects: List<Effect>) {
        engine?.applyVideoEffects(effects)
    }

    public fun isPictureEffectsActive(): Boolean = engine?.isPictureEffectsActive ?: false

    public fun isPictureHdrSource(): Boolean = engine?.isPictureHdrSource ?: false

    public val isTunnelingEnabled: Boolean
        get() = engine?.isTunnelingEnabled ?: false

    override fun getTrackInfo(): TrackInfo = engine?.getTrackInfo() ?: TrackInfo()

    public val trackChanges: StateFlow<Long>? get() = engine?.trackChanges

    public fun selectAutomaticVideoQuality(): Boolean = engine?.selectAutomaticVideoQuality() == true

    override fun setTrack(track: TrackInfoBean?) {
        engine?.setTrack(track)
    }

    internal fun selectTrack(track: TrackInfoBean?) {
        engine?.selectTrack(track)
    }

    public fun restoreTracks() {
        engine?.restoreTracks()
    }

    internal fun loadDefaultSubtitleTrack() {
        engine?.loadDefaultSubtitleTrack()
    }

    public fun ensureSubtitleTrackSelected() {
        engine?.ensureSubtitleTrackSelected()
    }

    public fun setOnCuesListener(listener: OnCuesListener?) {
        onCuesListener = listener
        engine?.setOnCuesListener(listener?.let { target -> { cues -> target.onCues(cues) } })
    }

    /** 离场页只释放自己注册的监听，避免转场动画结束时清掉新页的字幕。 */
    public fun clearOnCuesListener(listener: OnCuesListener) {
        if (onCuesListener === listener) setOnCuesListener(null)
    }

    public fun setInternalSubtitleDelay(milliseconds: Int) {
        engine?.setInternalSubtitleDelay(milliseconds)
    }

    public fun droppedFrames(): Long = engine?.droppedFrames ?: 0L

    public fun rebufferCount(): Int = engine?.rebufferCount ?: 0

    public fun videoDecoderName(): String = engine?.videoDecoderName ?: ""

    public fun videoDecodeKind(): PlayerDecodeKind = engine?.videoDecodeKind ?: PlayerDecodeKind.UNKNOWN

    public fun audioCodecChoice(): AudioCodecChoice? = engine?.audioCodecChoice

    public fun audioRendererName(): String? = engine?.audioRendererName

    public fun measuredFrameRate(): Float = engine?.measuredFrameRate ?: 0f

    public fun sampleFrameRate() {
        engine?.sampleFrameRate()
    }

    public fun setFrameRateTracking(enabled: Boolean) {
        engine?.setFrameRateTracking(enabled)
    }

    public val selectedVideoFormat: Format?
        get() = engine?.getSelectedVideoFormat()

    public val selectedAudioFormat: Format?
        get() = engine?.getSelectedAudioFormat()

    internal fun lastErrorKind(): Int = engine?.lastErrorKind ?: ERROR_KIND_UNKNOWN

    internal fun lastErrorTrackKind(): Int = engine?.lastErrorTrackKind ?: ERROR_TRACK_UNKNOWN

    internal fun lastErrorFormatId(): String? = engine?.lastErrorFormatId

    internal fun lastErrorCodeName(): String? = engine?.lastErrorCodeName

    internal fun lastErrorHttpStatus(): Int = engine?.lastErrorHttpStatus ?: 0

    internal fun lastErrorExceedsDecodeCapability(): Boolean = engine?.lastErrorExceedsDecodeCapability ?: false

    internal fun lastErrorTenBitFormat(): Boolean = engine?.lastErrorTenBitFormat ?: false

    private fun bufferTimes(): Int {
        val value = PlayerKv.get(PlayerKvKeys.BUFFER_TIMES, PlayerKvKeys.BUFFER_TIMES_DEFAULT)
        return value.coerceIn(1, 10)
    }

    @JvmSuppressWildcards
    public fun interface OnCuesListener {
        public fun onCues(cues: List<Cue>)
    }

    public companion object {
        internal const val ERROR_KIND_UNKNOWN = 0
        internal const val ERROR_KIND_NETWORK = 1
        internal const val ERROR_KIND_DECODE = 2

        internal const val ERROR_TRACK_UNKNOWN = 0
        internal const val ERROR_TRACK_AUDIO = 1
        internal const val ERROR_TRACK_VIDEO = 2

        @JvmStatic
        public fun setPreferSoftwareDecode(prefer: Boolean) {
            CodecPreferences.setPreferSoftwareDecode(prefer)
        }

        @JvmStatic
        public fun isPreferSoftwareDecode(): Boolean = CodecPreferences.isPreferSoftwareDecode()
    }
}
