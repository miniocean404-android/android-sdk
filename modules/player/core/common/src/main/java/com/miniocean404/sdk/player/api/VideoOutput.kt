package com.miniocean404.sdk.player.api

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import kotlin.math.roundToInt

@SuppressLint("ViewConstructor") // 由 PlayerController 绑定输出，禁止从 XML 创建。
internal class VideoOutput(
    context: Context,
    private val bind: (VideoOutput, Surface?) -> Unit,
    private val sizeChanged: (VideoOutput, Int, Int) -> Unit,
) : FrameLayout(context),
    SurfaceHolder.Callback {
    private var video = SurfaceView(context)
    private var ratio = 0f

    val surface: Surface
        get() = video.holder.surface

    fun attachTo(engine: PlayerEngine) {
        engine.setSurface(surface)
        val frame = video.holder.surfaceFrame
        if (!frame.isEmpty) engine.setSurfaceSize(frame.width(), frame.height())
    }

    init {
        attachVideo()
    }

    // 软件解码可能仍占用旧 Surface 的生产端，硬件解码器不能复用该队列。
    fun replaceSurface() {
        video.holder.removeCallback(this)
        removeView(video)
        video = SurfaceView(context)
        attachVideo()
    }

    private fun attachVideo() {
        video.holder.addCallback(this)
        addView(video, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
    }

    override fun surfaceCreated(holder: SurfaceHolder) = bind(this, holder.surface)

    override fun surfaceDestroyed(holder: SurfaceHolder) = bind(this, null)

    override fun surfaceChanged(
        holder: SurfaceHolder,
        format: Int,
        width: Int,
        height: Int,
    ) {
        if (width > 0 && height > 0) sizeChanged(this, width, height)
    }

    fun resize(state: PlayerState) {
        keepScreenOn = state.isPlaying
        if (state.videoWidth <= 0 || state.videoHeight <= 0) return
        val next = state.videoWidth.toFloat() / state.videoHeight
        if (ratio != next) {
            ratio = next
            requestLayout()
        }
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (ratio <= 0) return
        val width = minOf(measuredWidth, (measuredHeight * ratio).roundToInt())
        val height = minOf(measuredHeight, (measuredWidth / ratio).roundToInt())
        video.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
    }
}
