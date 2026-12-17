package com.miniocean404.sdk.components.avbox

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

public class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    public val initialValue: Float,
    public val valueRange: ClosedRange<Float>,
    public val visibilityThreshold: Float,
    public val initialScale: Float,
    public val pressedScale: Float,
    public val canDrag: (Offset) -> Boolean = { true },
    public val onDragStarted: DampedDragAnimation.(position: Offset) -> Unit,
    public val onDragStopped: DampedDragAnimation.() -> Unit,
    public val onDrag: DampedDragAnimation.(size: IntSize, dragAmount: Offset) -> Unit,
    private val enabled: () -> Boolean = { true },
) {
    private val valueAnimationSpec = spring(1f, 1000f, visibilityThreshold)
    private val velocityAnimationSpec = spring(0.5f, 300f, visibilityThreshold * 10f)
    private val pressProgressAnimationSpec = spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec = spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec = spring(0.7f, 250f, 0.001f)

    private val valueAnimation = Animatable(initialValue, visibilityThreshold)
    private val velocityAnimation = Animatable(0f, 5f)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(initialScale, 0.001f)
    private val scaleYAnimation = Animatable(initialScale, 0.001f)

    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()

    public val value: Float get() = valueAnimation.value
    public val targetValue: Float get() = valueAnimation.targetValue
    public val pressProgress: Float get() = pressProgressAnimation.value
    public val scaleX: Float get() = scaleXAnimation.value
    public val scaleY: Float get() = scaleYAnimation.value
    public val velocity: Float get() = velocityAnimation.value

    public val modifier: Modifier =
        Modifier.pointerInput(this) {
            inspectDragGestures(
                enabled = enabled,
                onDragStart = { down ->
                    onDragStarted(down.position)
                    press()
                },
                onDragEnd = {
                    onDragStopped()
                    release()
                },
                onDragCancel = {
                    onDragStopped()
                    release()
                },
            ) { change, dragAmount ->
                val isInside = canDrag(change.position)
                val wasInside = canDrag(change.previousPosition)
                if (isInside && wasInside) {
                    onDrag(size, dragAmount)
                }
            }
        }

    public fun press() {
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    public fun release() {
        animationScope.launch {
            awaitFrame()
            if (value != targetValue) {
                val threshold = (valueRange.endInclusive - valueRange.start) * 0.025f
                snapshotFlow { valueAnimation.value }
                    .filter { abs(it - valueAnimation.targetValue) < threshold }
                    .first()
            }
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
        }
    }

    public fun updateValue(value: Float) {
        val coercedTargetValue = value.coerceIn(valueRange)
        animationScope.launch {
            launch {
                valueAnimation.animateTo(coercedTargetValue, valueAnimationSpec) {
                    updateVelocity()
                }
            }
        }
    }

    public fun animateToValue(value: Float) {
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val coercedTargetValue = value.coerceIn(valueRange)
                launch { valueAnimation.animateTo(coercedTargetValue, valueAnimationSpec) }
                if (velocity != 0f) {
                    launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
                }
                release()
            }
        }
    }

    private fun updateVelocity() {
        velocityTracker.addPosition(
            System.currentTimeMillis(),
            Offset(value, 0f),
        )
        val targetVelocity =
            velocityTracker.calculateVelocity().x / (valueRange.endInclusive - valueRange.start)
        animationScope.launch {
            velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec)
        }
    }
}
