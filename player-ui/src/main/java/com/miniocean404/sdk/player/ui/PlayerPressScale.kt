package com.miniocean404.sdk.player.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

internal class PlayerPressState {
    var pressed by mutableStateOf(false)
        private set

    fun start() {
        pressed = true
    }

    fun stop() {
        pressed = false
    }
}

public const val PLAYER_PRESS_SCALE: Float = 0.9f

private const val PLAYER_PRESS_DAMPING = 0.75f

@Composable
public fun Modifier.playerPressEffect(
    onTap: () -> Unit,
    onLongClick: (() -> Unit)? = null,
): Modifier {
    val state = remember { PlayerPressState() }
    val scale =
        animateFloatAsState(
            targetValue = if (state.pressed) PLAYER_PRESS_SCALE else 1f,
            animationSpec =
                spring(
                    dampingRatio = PLAYER_PRESS_DAMPING,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            label = "playerPressScale",
        ).value
    val tap by rememberUpdatedState(onTap)
    val longClick by rememberUpdatedState(onLongClick)
    val hasLongClick = onLongClick != null
    return this
        .semantics {
            role = Role.Button
            onClick {
                tap()
                true
            }
            if (hasLongClick) {
                onLongClick {
                    val action = longClick ?: return@onLongClick false
                    action()
                    true
                }
            }
        }.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }.pointerInput(hasLongClick) {
            detectTapGestures(
                onPress = {
                    state.start()
                    tryAwaitRelease()
                    state.stop()
                },
                onTap = { tap() },
                onLongPress =
                    if (hasLongClick) {
                        { longClick?.invoke() }
                    } else {
                        null
                    },
            )
        }
}
