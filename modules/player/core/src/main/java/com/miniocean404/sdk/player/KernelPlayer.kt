package com.miniocean404.sdk.player

import android.view.Surface
import android.view.SurfaceHolder
import com.miniocean404.sdk.player.state.PlayState
import kotlinx.coroutines.flow.StateFlow

public abstract class KernelPlayer {
    public interface Listener {
        public fun onError()

        public fun onCompletion()

        public fun onInfo(
            what: Int,
            extra: Int,
        )

        public fun onPrepared()

        public fun onVideoSizeChanged(
            width: Int,
            height: Int,
        )

        public fun onKernelPlayStateChanged() {}
    }

    @JvmField
    protected var mPlayerEventListener: Listener? = null

    @Volatile
    private var mStartPosition: Long = 0

    @Volatile
    private var startPositionApplied: Boolean = false

    public abstract fun initPlayer()

    public abstract fun setDataSource(
        path: String,
        headers: Map<String, String>?,
    )

    public abstract fun start(): Boolean

    public abstract fun pause(): Boolean

    public abstract fun stop(): Boolean

    internal open fun abortStart() {}

    public abstract fun prepareAsync()

    internal fun setStartPosition(position: Long) {
        mStartPosition = maxOf(0L, position)
        startPositionApplied = false
    }

    protected val startPosition: Long
        get() = mStartPosition

    protected fun markStartPositionApplied() {
        startPositionApplied = true
    }

    internal fun isStartPositionApplied(): Boolean = startPositionApplied

    public abstract fun reset()

    internal open fun keepRenderViewOnReset(): Boolean = false

    internal open fun resetTrackSelection() {}

    public open fun getTrackInfo(): TrackInfo = TrackInfo()

    public open fun setTrack(track: TrackInfoBean?) {}

    public abstract val isPlaying: Boolean

    public abstract val playState: PlayState

    public abstract val stateFlow: StateFlow<PlayState>

    public abstract fun seekTo(time: Long)

    public abstract fun release()

    public abstract val currentPosition: Long

    public abstract val duration: Long

    public abstract val bufferedPercentage: Int

    public abstract fun setSurface(surface: Surface?)

    public abstract fun setDisplay(holder: SurfaceHolder?)

    internal open fun clearDisplay() {
        setSurface(null)
    }

    public abstract fun detachVideoSurface()

    public abstract fun setVolume(
        leftVolume: Float,
        rightVolume: Float,
    )

    public abstract fun setLooping(isLooping: Boolean)

    public abstract fun setOptions()

    public abstract fun setSpeed(speed: Float)

    public abstract val speed: Float

    public abstract val tcpSpeed: Long

    internal fun setPlayerEventListener(listener: Listener?) {
        mPlayerEventListener = listener
    }

    internal companion object {
        const val MEDIA_INFO_RENDERING_START = 3

        const val MEDIA_INFO_BUFFERING_START = 701

        const val MEDIA_INFO_BUFFERING_END = 702

        const val MEDIA_INFO_VIDEO_ROTATION_CHANGED = 10001
    }
}
