package com.miniocean404.sdk.player.api

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.View
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 一个控制器只管理一个前台播放会话。宿主在主线程调用，并在会话结束时 release。 */
public class PlayerController(
    context: Context,
    factories: List<PlayerEngineFactory>,
) {
    private val application = context.applicationContext
    private val registered = factories.associateBy { it.type }

    init {
        require(registered.isNotEmpty()) { "Register at least one player engine" }
        require(registered.size == factories.size) { "Player engine IDs must be unique" }
    }

    public val engines: List<PlayerEngineType> = registered.keys.toList()
    private val current = MutableStateFlow(PlayerState(engines.first()))
    public val state: StateFlow<PlayerState> = current.asStateFlow()

    private val main = Handler(Looper.getMainLooper())
    private val tick = Runnable { refresh() }
    private var source: PlayerSource? = null
    private var engine: PlayerEngine? = null
    private var output: VideoOutput? = null
    private var released = false

    public fun open(
        source: PlayerSource,
        positionMs: Long = 0L,
        autoPlay: Boolean = true,
    ) {
        require(positionMs >= 0)
        this.source = source
        prepare(
            source,
            PlayerState(
                engine = current.value.engine,
                positionMs = positionMs,
                speed = current.value.speed,
                playWhenReady = autoPlay,
                isBuffering = true,
            ),
        )
    }

    public fun switchEngine(type: PlayerEngineType) {
        require(type in registered) { "Unregistered player engine: ${type.id}" }
        if (type == current.value.engine) return
        val media = source
        if (media == null) {
            current.value = current.value.copy(engine = type)
        } else {
            prepare(media, checkNotNull(engine).state.resumeOn(type))
        }
    }

    private fun prepare(
        media: PlayerSource,
        initial: PlayerState,
    ) {
        check(!released) { "PlayerController already released" }
        disposeEngine()
        if (current.value.engine != initial.engine) {
            val previous = output
            output = null
            previous?.keepScreenOn = false
            previous?.replaceSurface()
        }
        current.value = initial
        val next = registered.getValue(initial.engine).create(application, ::refresh)
        engine = next
        output?.attachTo(next)
        next.prepare(media, initial)
        refresh()
    }

    public fun play() {
        val media = source ?: return
        if (current.value.ended || current.value.error != null) {
            open(media, if (current.value.ended) 0 else current.value.positionMs)
        } else {
            engine?.setPlayWhenReady(true)
            refresh()
        }
    }

    public fun pause() {
        engine?.setPlayWhenReady(false)
        refresh()
    }

    public fun seekTo(positionMs: Long) {
        val duration = current.value.durationMs
        engine?.seekTo(positionMs.coerceIn(0, if (duration > 0) duration else Long.MAX_VALUE))
        refresh()
    }

    public fun setSpeed(speed: Float) {
        require(speed.isFinite() && speed > 0f) { "Playback speed must be finite and positive" }
        current.value = current.value.copy(speed = speed)
        engine?.setSpeed(speed)
        refresh()
    }

    public fun createVideoView(context: Context): View =
        VideoOutput(context, ::bind) { view, width, height ->
            if (view === output) engine?.setSurfaceSize(width, height)
        }

    private fun bind(
        view: VideoOutput,
        surface: Surface?,
    ) {
        if (released || (surface == null && output !== view)) return
        output?.keepScreenOn = false
        output = if (surface != null) view else null
        engine?.setSurface(surface)
        output?.resize(current.value)
    }

    private fun refresh() {
        val snapshot = engine?.state ?: return
        current.value = snapshot
        output?.resize(snapshot)
        main.removeCallbacks(tick)
        if (snapshot.isPlaying) main.postDelayed(tick, 250)
    }

    private fun disposeEngine() {
        main.removeCallbacks(tick)
        val old = engine
        engine = null
        old?.release()
    }

    public fun release() {
        released = true
        disposeEngine()
        output?.keepScreenOn = false
        output = null
        source = null
        current.value = PlayerState(current.value.engine)
    }
}
