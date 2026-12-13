package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import com.miniocean404.sdk.player.PlayerLog
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

internal interface VideoGestureActions {
    fun inPlayback(): Boolean

    fun onSingleTap()

    fun onDoubleTapTogglePlay()

    fun supportsTripleTap(): Boolean = false

    fun onTripleTap() = Unit

    fun onLongPressStart(leftHalf: Boolean)

    fun onLongPressMove(verticalFraction: Float)

    fun onLongPressEnd(cancelled: Boolean)

    fun onSeekPreview(deltaFraction: Float)

    fun onSeekCommit()

    fun onSeekCancel()

    fun onBrightnessSlide(
        totalDeltaY: Float,
        thin: Boolean,
    )

    fun onVolumeSlide(
        totalDeltaY: Float,
        thin: Boolean,
    )

    fun onSlideEnd()
}

internal data class VideoGestureSession(
    val inPlayback: Boolean,
    val canChangePosition: Boolean,
    val enableInNormal: Boolean,
    val fullScreen: Boolean,
    val locked: Boolean,
    val paused: Boolean,
    val gestureEnabled: Boolean,
    val verticalSlidingDisabled: Boolean,
    val width: Int,
    val height: Int,
    val screenWidth: Int,
    val edge: Boolean,
    val fromTopBand: Boolean = false,
)

internal enum class GestureVerdict {
    IGNORE,

    CLAIMED,
}

internal class VideoGestureHandler(
    private val actions: VideoGestureActions,
    val longPressTimeoutMs: Long = 500L,
    val doubleTapTimeoutMs: Long = 300L,
    val doubleTapMinTimeMs: Long = 40L,
) {
    enum class Mode { UNDECIDED, SEEK, BRIGHTNESS, VOLUME, NONE }

    private var session: VideoGestureSession? = null
    private var mode = Mode.UNDECIDED
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var verticalTravel = 0f
    private var moved = false
    private var longPressed = false

    var lastTapTime: Long = -1L
        private set

    private var tapCount = 0

    val tapPending: Boolean get() = tapCount > 0

    val currentMode: Mode get() = mode

    val isLongPressing: Boolean get() = longPressed

    val hasMoved: Boolean get() = moved

    fun beginSession(
        session: VideoGestureSession,
        x: Float,
        y: Float,
    ): GestureVerdict {
        if (session.edge && !session.locked) return GestureVerdict.IGNORE
        this.session = session
        this.downX = x
        this.downY = y
        this.lastY = y
        this.verticalTravel = 0f
        this.mode = Mode.UNDECIDED
        this.moved = false
        this.longPressed = false

        return GestureVerdict.CLAIMED
    }

    fun onMove(
        x: Float,
        y: Float,
        touchSlop: Float,
    ): Boolean {
        val s = session ?: return false
        if (longPressed) {
            actions.onLongPressMove((y - downY) / s.height)
            return true
        }
        verticalTravel += abs(y - lastY)
        lastY = y
        val dx = x - downX
        val dy = y - downY
        val verticalSlop = minOf(VERTICAL_START_SLOP_PX, s.height * VERTICAL_START_FRACTION)

        if (!moved) {
            if (abs(dx) > touchSlop || abs(dy) > verticalSlop) {
                moved = true
            } else {
                return false
            }
        }

        if (mode == Mode.UNDECIDED) {
            val adx = abs(dx)
            val ady = abs(dy)
            if (adx > ady) {
                if (adx <= touchSlop) return false
            } else {
                if (ady <= verticalSlop) return false
            }
            mode = decideMode(dx, dy, s)
        }
        return when (mode) {
            Mode.SEEK -> {
                actions.onSeekPreview(dx / s.width)
                true
            }

            Mode.BRIGHTNESS -> {
                actions.onBrightnessSlide(dy, verticalTravel >= s.height * SLIDE_THIN_FRACTION)
                true
            }

            Mode.VOLUME -> {
                actions.onVolumeSlide(dy, verticalTravel >= s.height * SLIDE_THIN_FRACTION)
                true
            }

            Mode.NONE, Mode.UNDECIDED -> {
                false
            }
        }
    }

    private fun decideMode(
        dx: Float,
        dy: Float,
        s: VideoGestureSession,
    ): Mode {
        if (s.locked) return Mode.NONE
        if (!s.inPlayback) return Mode.NONE
        val horizontal = abs(dx) > abs(dy)
        if (horizontal) {
            return if (s.canChangePosition) Mode.SEEK else Mode.NONE
        }
        if (s.fromTopBand) return Mode.NONE
        if (!s.fullScreen && !s.enableInNormal) return Mode.NONE
        if (s.verticalSlidingDisabled) return Mode.NONE
        return if (downX >= s.screenWidth / 2f) Mode.VOLUME else Mode.BRIGHTNESS
    }

    fun maybeLongPress(): Boolean {
        val s = session ?: return false
        if (moved || longPressed) return false
        if (s.locked || s.paused) return false
        if (!s.inPlayback) return false
        longPressed = true
        actions.onLongPressStart(leftHalf = downX < s.width / 2f)
        return true
    }

    fun endSession(
        cancelled: Boolean,
        nowMs: Long,
    ): EndResult {
        val s = session ?: return EndResult.NONE
        val endedMode = mode
        session = null
        mode = Mode.UNDECIDED

        if (longPressed) {
            longPressed = false
            clearPendingTap()
            actions.onLongPressEnd(cancelled)
            return EndResult.NONE
        }

        if (moved) {
            clearPendingTap()
            if (endedMode == Mode.SEEK) {
                if (cancelled) actions.onSeekCancel() else actions.onSeekCommit()
            } else if (endedMode == Mode.BRIGHTNESS || endedMode == Mode.VOLUME) {
                actions.onSlideEnd()
            }
            return EndResult.NONE
        }

        if (cancelled) {
            clearPendingTap()
            return EndResult.NONE
        }

        if (s.locked) {
            clearPendingTap()
            actions.onSingleTap()
            return EndResult.NONE
        }

        if (tapPending && !withinDoubleTapWindow(nowMs)) confirmPendingTap()
        if (tapPending && nowMs - lastTapTime < doubleTapMinTimeMs) return EndResult.NONE
        val supportsTripleTap = s.gestureEnabled && actions.supportsTripleTap()
        if (tapCount == 2) {
            if (supportsTripleTap) {
                clearPendingTap()
                actions.onTripleTap()
                return EndResult.TRIPLE_TAP
            }
            confirmPendingTap()
        }
        if (tapCount == 1 && !supportsTripleTap) {
            clearPendingTap()
            actions.onDoubleTapTogglePlay()
            return EndResult.DOUBLE_TAP
        }
        lastTapTime = nowMs
        tapCount++
        return EndResult.TAP_PENDING
    }

    enum class EndResult {
        DOUBLE_TAP,

        TRIPLE_TAP,

        TAP_PENDING,

        NONE,
    }

    fun markSingleTapConfirmed(): Boolean {
        if (tapCount != 1) return false
        clearPendingTap()
        actions.onSingleTap()
        return true
    }

    internal fun confirmPendingTap() {
        if (tapCount == 2) {
            clearPendingTap()
            actions.onDoubleTapTogglePlay()
        } else {
            markSingleTapConfirmed()
        }
    }

    internal fun clearPendingTap() {
        tapCount = 0
        lastTapTime = -1L
    }

    fun withinDoubleTapWindow(nowMs: Long): Boolean = tapPending && nowMs - lastTapTime in 0L..doubleTapTimeoutMs
}

internal fun Modifier.videoGestureLayer(
    handler: VideoGestureHandler,
    sessionProvider: (IntSize, downY: Float) -> VideoGestureSession?,
    onTapPending: () -> Unit = {},
): Modifier =
    composed {
        val currentSessionProvider by rememberUpdatedState(sessionProvider)
        val currentOnTapPending by rememberUpdatedState(onTapPending)
        this
            .pointerInput(handler) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    // 使用指针作用域的实时尺寸，避免重组后尺寸回调与协程捕获不同局部变量。
                    val snapshot = currentSessionProvider(size, down.position.y) ?: return@awaitEachGesture
                    if (handler.beginSession(snapshot, down.position.x, down.position.y) ==
                        GestureVerdict.IGNORE
                    ) {
                        return@awaitEachGesture
                    }

                    val touchSlop = viewConfiguration.touchSlop
                    var release: PointerInputChange? = null
                    try {
                        val movedBeforeLongPress =
                            withTimeoutOrNull(handler.longPressTimeoutMs) {
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Final)
                                    val c = e.changes.firstOrNull { it.id == down.id } ?: continue
                                    if (!c.pressed) {
                                        release = c
                                        return@withTimeoutOrNull false
                                    }
                                    if (!c.isConsumed && handler.onMove(c.position.x, c.position.y, touchSlop)) c.consume()
                                    if (handler.hasMoved) return@withTimeoutOrNull true
                                }
                                @Suppress("UNREACHABLE_CODE")
                                false
                            }

                        if (movedBeforeLongPress == null) handler.maybeLongPress()

                        while (release == null) {
                            val e = awaitPointerEvent(PointerEventPass.Final)
                            val c = e.changes.firstOrNull { it.id == down.id } ?: continue
                            if (!c.pressed) {
                                release = c
                            } else {
                                if (c.isConsumed && handler.isLongPressing) return@awaitEachGesture
                                if (c.isConsumed) continue
                                if (handler.onMove(c.position.x, c.position.y, touchSlop)) c.consume()
                            }
                        }

                        val up = checkNotNull(release)
                        // Compose 派发的 ACTION_CANCEL 会生成已消费的抬起事件。
                        val cancelled = up.isConsumed
                        if (!cancelled && up.position != up.previousPosition &&
                            (handler.isLongPressing || handler.currentMode == VideoGestureHandler.Mode.SEEK)
                        ) {
                            if (handler.onMove(up.position.x, up.position.y, touchSlop)) up.consume()
                        }
                        if (VERBOSE_GESTURE_LOG) {
                            PlayerLog.i(
                                "echo-gesture: mode=" + handler.currentMode +
                                    " cancelled=" + cancelled + " fromTopBand=" + snapshot.fromTopBand,
                            )
                        }
                        if (handler.endSession(cancelled, up.uptimeMillis) == VideoGestureHandler.EndResult.TAP_PENDING) {
                            currentOnTapPending()
                        }
                    } finally {
                        handler.endSession(cancelled = true, nowMs = down.uptimeMillis)
                    }
                }
            }
    }

internal const val VERBOSE_GESTURE_LOG = false

private const val VERTICAL_START_SLOP_PX = 8f
private const val VERTICAL_START_FRACTION = 0.02f
private const val SLIDE_THIN_FRACTION = 0.05f

internal fun isInEdgeBand(
    x: Float,
    y: Float,
    width: Int,
    height: Int,
    bandPx: Float,
): Boolean = x < bandPx || y < bandPx || x > width - bandPx || y > height - bandPx

internal fun isInBottomGestureBand(
    downY: Float,
    height: Int,
    bandPx: Float,
): Boolean = height > 0 && bandPx > 0f && downY >= height - bandPx
