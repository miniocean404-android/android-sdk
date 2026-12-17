@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.miniocean404.sdk.components.avbox

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

public val PressMorphCornerRadius: Dp = 8.dp

public val PressMorphButtonShapes: ButtonShapes =
    ButtonShapes(
        shape = RoundedCornerShape(percent = 50),
        pressedShape = RoundedCornerShape(PressMorphCornerRadius),
    )

private const val PRESS_SCALE_DAMPING = 0.6f

@Composable
public fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale =
        animateFloatAsState(
            targetValue = if (pressed) pressedScale else 1f,
            animationSpec =
                spring(
                    dampingRatio = PRESS_SCALE_DAMPING,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            label = "pressScale",
        )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
