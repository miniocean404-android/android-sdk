package com.miniocean404.sdk.player.api

import android.content.Context
import android.view.Surface

public data class PlayerEngineType(
    public val id: String,
) {
    init {
        require(id.isNotBlank()) { "An engine ID is required" }
    }

    public companion object {
        public val EXO: PlayerEngineType = PlayerEngineType("Exo")
        public val IJK: PlayerEngineType = PlayerEngineType("IJK")
        public val MPV: PlayerEngineType = PlayerEngineType("MPV")
        public val VLC: PlayerEngineType = PlayerEngineType("VLC")
        public val SYSTEM: PlayerEngineType = PlayerEngineType("系统")
    }
}

public class PlayerSource(
    public val uri: String,
    headers: Map<String, String> = emptyMap(),
) {
    public val headers: Map<String, String> = headers.toMap()

    init {
        require(uri.isNotBlank()) { "A media URI is required" }
        require(
            this.headers.all { (key, value) ->
                key.isNotBlank() && key.none { it <= ' ' || it == ':' } && value.none { it == '\r' || it == '\n' }
            },
        ) { "Invalid HTTP header name or value" }
    }
}

public data class PlayerState(
    public val engine: PlayerEngineType,
    public val positionMs: Long = 0L,
    public val durationMs: Long = 0L,
    public val speed: Float = 1f,
    public val playWhenReady: Boolean = false,
    public val isPlaying: Boolean = false,
    public val isBuffering: Boolean = false,
    public val ended: Boolean = false,
    public val error: Throwable? = null,
    public val videoWidth: Int = 0,
    public val videoHeight: Int = 0,
) {
    internal fun resumeOn(type: PlayerEngineType): PlayerState =
        PlayerState(
            engine = type,
            positionMs = if (ended) 0 else positionMs,
            speed = speed,
            playWhenReady = playWhenReady && !ended,
            isBuffering = true,
        )
}

public interface PlayerEngineFactory {
    public val type: PlayerEngineType

    /** 每次打开片源创建一个实例。播放状态变化时在主线程调用 onChanged。 */
    public fun create(
        context: Context,
        onChanged: () -> Unit,
    ): PlayerEngine
}

/** 由 PlayerController 在主线程调用。加载、解码等耗时操作由实现异步调度。 */
public interface PlayerEngine {
    public val state: PlayerState

    public fun prepare(
        source: PlayerSource,
        initial: PlayerState,
    )

    public fun setSurface(surface: Surface?)

    /** 渲染目标的实际像素尺寸，与片源分辨率独立。 */
    public fun setSurfaceSize(
        width: Int,
        height: Int,
    ): Unit = Unit

    public fun setPlayWhenReady(play: Boolean)

    public fun seekTo(positionMs: Long)

    public fun setSpeed(speed: Float)

    public fun release()
}
