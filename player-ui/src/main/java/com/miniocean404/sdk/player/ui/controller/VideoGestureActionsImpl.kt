package com.miniocean404.sdk.player.ui.controller

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.miniocean404.sdk.player.AppPlayerView
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.state.PlayState
import com.miniocean404.sdk.player.ui.GestureHelper
import com.miniocean404.sdk.player.ui.HoldGestureSetting
import com.miniocean404.sdk.player.ui.LongPressPlaybackSpeed
import com.miniocean404.sdk.player.ui.VERBOSE_GESTURE_LOG
import com.miniocean404.sdk.player.ui.VideoGestureActions
import com.miniocean404.sdk.player.ui.VideoGestureSession
import com.miniocean404.sdk.player.ui.isInBottomGestureBand
import com.miniocean404.sdk.player.ui.playerWindowBrightness
import com.miniocean404.sdk.player.ui.state.HoldGestureHint
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal class VideoGestureActionsImpl(
    private val host: VideoPlayerController,
) : VideoGestureActions {
    private val slideFullWidthMs = 120000f

    private val verticalRangePerScreen = 2.5f

    private val topBandFraction = 0.15f

    private val bottomBandFallbackDp = 24f

    private var seekOrigin: PlayerActionsDelegate.SeekOrigin? = null
    private var seekId: Long? = null

    private class HoldPlayback(
        val player: AppPlayerView,
        val originalSpeed: Float,
        val holdSpeed: Float,
        val allowLock: Boolean,
        var phase: HoldGestureHint,
    ) {
        val mediaPlayer = player.mediaPlayer
        val contentGen = player.contentGen
        val rewindOriginMs = if (phase == HoldGestureHint.Rewind) player.currentPosition else 0L
        val startedAtMs = SystemClock.uptimeMillis()

        fun matches(host: VideoPlayerController): Boolean =
            host.playerView === player && player.videoController === host &&
                player.contentGen == contentGen && player.mediaPlayer === mediaPlayer
    }

    private var holdPlayback: HoldPlayback? = null
    private val hideHoldHint = Runnable { host.state.updateHoldGestureHint(null) }
    private val rewindTick = Runnable { advanceRewind() }

    private var brightnessBase: Float? = null

    private var volumeBase: Int? = null

    private var lastAppliedBrightness = Float.NaN
    private var lastAppliedVolume = Int.MIN_VALUE

    private var cachedStreamMax = 0

    private val audioManager: AudioManager? by lazy {
        host.context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private val systemEffects = SystemEffectDispatcher({ host.playerActivity() }, { audioManager })

    override fun inPlayback(): Boolean = host.isInPlaybackState()

    private fun bottomGestureBandPx(activity: Activity?): Float {
        val density = activity?.resources?.displayMetrics?.density ?: 3f
        val fallback = bottomBandFallbackDp * density
        val decor = activity?.window?.decorView ?: return fallback
        val insets = ViewCompat.getRootWindowInsets(decor) ?: return fallback
        val system = insets.getInsets(WindowInsetsCompat.Type.systemGestures()).bottom
        return maxOf(system.toFloat(), fallback)
    }

    fun beginSession(
        width: Int,
        height: Int,
        screenWidth: Int,
        downY: Float,
    ): VideoGestureSession {
        seekOrigin = host.actions.seekOrigin()
        seekId = null
        val activity = host.playerActivity()
        brightnessBase = activity?.playerWindowBrightness()
        volumeBase = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)
        cachedStreamMax = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
        lastAppliedBrightness = Float.NaN
        lastAppliedVolume = Int.MIN_VALUE
        val paused = host.state.playState == PlayState.PAUSED
        return VideoGestureSession(
            inPlayback = host.isInPlaybackState(),
            canChangePosition = host.gestureCanChangePosition() && seekOrigin != null,
            enableInNormal = host.gestureEnableInNormal(),
            fullScreen = host.state.playerState == AppPlayerView.PLAYER_FULL_SCREEN,
            locked = host.isLocked,
            paused = paused,
            gestureEnabled = host.gestureEnabled(),
            verticalSlidingDisabled =
                GestureHelper.isControlDisabled() ||
                    (host.state.previewMode && !host.state.allowVerticalGesturesInPreview),
            width = width,
            height = height,
            screenWidth = screenWidth,
            edge = isInBottomGestureBand(downY, height, bottomGestureBandPx(activity)),
            fromTopBand = downY < height * topBandFraction,
        )
    }

    override fun onSingleTap() {
        if (host.isLocked) {
            host.showLockView()
            return
        }
        host.actions.toggleControls()
    }

    override fun onDoubleTapTogglePlay() {
        if (host.isLocked) return
        if (!host.isInPlaybackState()) return
        host.togglePlayFromGesture()
    }

    override fun supportsTripleTap(): Boolean = host.canUseCornerPlayback()

    override fun onTripleTap() {
        host.showCornerPlayback(CornerPlayback.Paused)
    }

    override fun onLongPressStart(leftHalf: Boolean) {
        val player = host.playerView ?: return
        if (host.isLocked || !player.isPlaying) return
        val existing = holdPlayback
        if (existing != null && existing.matches(host) && existing.phase == HoldGestureHint.Locked) {
            showHoldPhase(existing, HoldGestureHint.SlideToRestore)
            return
        }
        discardHold()
        val rewind = leftHalf && host.gestureCanChangePosition() && HoldGestureSetting.Rewind.read()
        val hold =
            HoldPlayback(
                player = player,
                originalSpeed = host.currentSpeed(),
                holdSpeed = LongPressPlaybackSpeed.read(),
                allowLock = HoldGestureSetting.Lock.read(),
                phase = if (rewind) HoldGestureHint.Rewind else HoldGestureHint.Forward,
            )
        holdPlayback = hold
        host.state.updateSpeedOld(hold.originalSpeed)
        host.state.updateSpeedBoostValue(hold.holdSpeed)
        showHoldPhase(hold, hold.phase)
        if (rewind) {
            player.pause()
            if (hold.rewindOriginMs > 0) host.uiHandler.postDelayed(rewindTick, REWIND_STEP_MS)
        } else {
            host.setSpeedFromGesture(hold.holdSpeed)
        }
    }

    override fun onLongPressMove(verticalFraction: Float) {
        val hold = holdPlayback ?: return
        if (!hold.matches(host)) return
        val next =
            when (hold.phase) {
                HoldGestureHint.Forward, HoldGestureHint.ReleaseToLock -> {
                    if (hold.allowLock && verticalFraction <= -HOLD_SLIDE_FRACTION) {
                        HoldGestureHint.ReleaseToLock
                    } else {
                        HoldGestureHint.Forward
                    }
                }

                HoldGestureHint.SlideToRestore, HoldGestureHint.ReleaseToRestore -> {
                    if (verticalFraction >= HOLD_SLIDE_FRACTION) {
                        HoldGestureHint.ReleaseToRestore
                    } else {
                        HoldGestureHint.SlideToRestore
                    }
                }

                else -> {
                    return
                }
            }
        if (hold.phase != next) showHoldPhase(hold, next)
    }

    override fun onLongPressEnd(cancelled: Boolean) {
        val hold = holdPlayback ?: return
        if (!hold.matches(host)) {
            discardHold()
            return
        }
        when (hold.phase) {
            HoldGestureHint.ReleaseToLock -> {
                if (cancelled) cancelHold() else lockHold(hold)
            }

            HoldGestureHint.SlideToRestore -> {
                lockHold(hold)
            }

            HoldGestureHint.ReleaseToRestore -> {
                if (cancelled) {
                    lockHold(hold)
                } else {
                    cancelHold()
                    flashHoldHint(HoldGestureHint.Restored)
                }
            }

            HoldGestureHint.Forward, HoldGestureHint.Rewind -> {
                cancelHold()
            }

            else -> {
                Unit
            }
        }
    }

    private fun showHoldPhase(
        hold: HoldPlayback,
        phase: HoldGestureHint,
    ) {
        host.uiHandler.removeCallbacks(hideHoldHint)
        hold.phase = phase
        host.state.updateHoldGestureHint(phase)
    }

    private fun lockHold(hold: HoldPlayback) {
        hold.phase = HoldGestureHint.Locked
        flashHoldHint(hold.phase)
    }

    private fun flashHoldHint(hint: HoldGestureHint) {
        host.uiHandler.removeCallbacks(hideHoldHint)
        host.state.updateHoldGestureHint(hint)
        host.uiHandler.postDelayed(hideHoldHint, HOLD_CONFIRMATION_MS)
    }

    private fun advanceRewind() {
        val hold = holdPlayback ?: return
        if (!hold.matches(host)) {
            discardHold()
            return
        }
        val elapsedMs = SystemClock.uptimeMillis() - hold.startedAtMs
        val positionMs = (hold.rewindOriginMs - (elapsedMs * hold.holdSpeed).roundToLong()).coerceAtLeast(0)
        hold.player.seekTo(positionMs)
        host.state.updatePosition(positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        if (positionMs > 0) host.uiHandler.postDelayed(rewindTick, REWIND_STEP_MS)
    }

    fun changeHoldSetting(
        setting: HoldGestureSetting,
        enabled: Boolean,
    ) {
        setting.save(enabled)
        val hold = holdPlayback ?: return
        val inUse =
            when (setting) {
                HoldGestureSetting.Lock -> hold.phase == HoldGestureHint.Locked
                HoldGestureSetting.Rewind -> hold.phase == HoldGestureHint.Rewind
            }
        if (!enabled && inUse) cancelHold()
    }

    fun discardHold() {
        holdPlayback = null
        host.uiHandler.removeCallbacks(rewindTick)
        host.uiHandler.removeCallbacks(hideHoldHint)
        host.state.updateHoldGestureHint(null)
    }

    fun cancelHold() {
        val hold = holdPlayback
        discardHold()
        if (hold == null || !hold.matches(host)) return
        if (hold.phase == HoldGestureHint.Rewind) {
            hold.player.resume()
        } else {
            hold.player.setSpeed(hold.originalSpeed)
        }
    }

    override fun onSeekPreview(deltaFraction: Float) {
        val origin = seekOrigin ?: return
        if (host.isLocked) return
        val id = seekId ?: host.actions.beginSeek(origin)?.also { seekId = it } ?: return
        host.actions.previewSeekDelta(id, (deltaFraction * slideFullWidthMs).roundToLong())
    }

    override fun onSeekCommit() {
        seekId?.let(host.actions::onSeekFinished)
        seekId = null
    }

    override fun onSeekCancel() {
        seekId?.let(host.actions::onSeekCancelled)
        seekId = null
    }

    fun clearSeekOrigin() {
        seekOrigin = null
    }

    override fun onSlideEnd() {
        host.onSlideEnd()
    }

    override fun onBrightnessSlide(
        totalDeltaY: Float,
        thin: Boolean,
    ) {
        if (host.isLocked) return
        if (host.playerActivity() == null) return
        val height = host.height
        if (height <= 0) return
        val base = brightnessBase ?: return
        val delta = -totalDeltaY / (height * verticalRangePerScreen)
        var target = base + delta
        if (target < 0f) target = 0f
        if (target > 1f) target = 1f
        if (target != lastAppliedBrightness) {
            systemEffects.dispatch(SystemEffect.Brightness(target))
            lastAppliedBrightness = target
        }
        if (VERBOSE_GESTURE_LOG) {
            PlayerLog.i(
                "echo-slide: kind=brightness dy=" + totalDeltaY + " h=" + height +
                    " base=" + base + " target=" + target,
            )
        }
        host.showSlideHint(target, brightness = true, thin = thin)
    }

    override fun onVolumeSlide(
        totalDeltaY: Float,
        thin: Boolean,
    ) {
        if (host.isLocked) return
        if (audioManager == null) return
        val height = host.height
        if (height <= 0) return
        val streamMax = cachedStreamMax
        if (streamMax <= 0) return
        val base = volumeBase ?: return
        val delta = -totalDeltaY / (height * verticalRangePerScreen) * streamMax
        var index = base + delta
        if (index > streamMax) index = streamMax.toFloat()
        if (index < 0f) index = 0f
        val applied = index.roundToInt()
        if (applied != lastAppliedVolume) {
            systemEffects.dispatch(SystemEffect.Volume(applied))
            lastAppliedVolume = applied
        }
        if (VERBOSE_GESTURE_LOG) {
            PlayerLog.i(
                "echo-slide: kind=volume dy=" + totalDeltaY + " h=" + height +
                    " base=" + base + " max=" + streamMax + " target=" + index,
            )
        }
        host.showSlideHint(index / streamMax, brightness = false, thin = thin)
    }
}

private const val HOLD_SLIDE_FRACTION = 0.05f
private const val REWIND_STEP_MS = 120L
private const val HOLD_CONFIRMATION_MS = 1_200L
