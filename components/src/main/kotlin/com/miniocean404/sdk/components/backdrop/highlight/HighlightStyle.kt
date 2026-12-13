package com.kyant.backdrop.highlight

import androidx.annotation.FloatRange
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastCoerceAtMost
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.RuntimeShaderCache
import com.kyant.backdrop.internal.AMBIENT_HIGHLIGHT_SHADER_STRING
import com.kyant.backdrop.internal.DEFAULT_HIGHLIGHT_SHADER_STRING
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlin.math.PI

@Immutable
public interface HighlightStyle {
    public val color: Color

    public val blendMode: BlendMode

    public fun DrawScope.createShader(
        shape: Shape,
        runtimeShaderCache: RuntimeShaderCache,
    ): RuntimeShader?

    @Immutable
    public data class Plain(
        override val color: Color = Color.White.copy(alpha = 0.38f),
        override val blendMode: BlendMode = BlendMode.Plus,
    ) : HighlightStyle {
        override fun DrawScope.createShader(
            shape: Shape,
            runtimeShaderCache: RuntimeShaderCache,
        ): RuntimeShader? = null
    }

    @Immutable
    public data class Default(
        override val color: Color = Color.White.copy(alpha = 0.5f),
        override val blendMode: BlendMode = BlendMode.Plus,
        val angle: Float = 45f,
        @param:FloatRange(from = 0.0) val falloff: Float = 1f,
    ) : HighlightStyle {
        override fun DrawScope.createShader(
            shape: Shape,
            runtimeShaderCache: RuntimeShaderCache,
        ): RuntimeShader? =
            if (isRuntimeShaderSupported()) {
                runtimeShaderCache
                    .obtainRuntimeShader(
                        "Default",
                        DEFAULT_HIGHLIGHT_SHADER_STRING,
                    ).apply {
                        setFloatUniform("size", size.width, size.height)
                        setFloatUniform("cornerRadii", getCornerRadii(shape))
                        setColorUniform("color", color.copy(alpha = 1f))
                        setFloatUniform("angle", angle * (PI / 180f).toFloat())
                        setFloatUniform("falloff", falloff)
                    }
            } else {
                null
            }
    }

    @Immutable
    public data class Ambient(
        @param:FloatRange(from = 0.0, to = 1.0) val intensity: Float = 0.38f,
        // fork 新增(上游硬编码 45°):45° 给出的是"右下受光",要"上亮下暗"须传 -90
        val angle: Float = 45f,
    ) : HighlightStyle {
        override val color: Color = Color.White.copy(alpha = intensity)

        override val blendMode: BlendMode = DrawScope.DefaultBlendMode

        override fun DrawScope.createShader(
            shape: Shape,
            runtimeShaderCache: RuntimeShaderCache,
        ): RuntimeShader? =
            if (isRuntimeShaderSupported()) {
                runtimeShaderCache
                    .obtainRuntimeShader(
                        "Ambient",
                        AMBIENT_HIGHLIGHT_SHADER_STRING,
                    ).apply {
                        setFloatUniform("size", size.width, size.height)
                        setFloatUniform("cornerRadii", getCornerRadii(shape))
                        setFloatUniform("angle", angle * (PI / 180f).toFloat())
                        setFloatUniform("falloff", 1f)
                    }
            } else {
                null
            }
    }

    public companion object {
        @Stable
        public val Default: Default = Default()

        @Stable
        public val Ambient: Ambient = Ambient()

        @Stable
        public val Plain: Plain = Plain()
    }
}

private fun DrawScope.getCornerRadii(shape: Shape): FloatArray {
    val size = size
    val maxRadius = size.minDimension / 2f
    val shape = shape as? CornerBasedShape ?: return FloatArray(4) { maxRadius }
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val topLeft =
        if (isLtr) {
            shape.topStart.toPx(size, this)
        } else {
            shape.topEnd.toPx(size, this)
        }
    val topRight =
        if (isLtr) {
            shape.topEnd.toPx(size, this)
        } else {
            shape.topStart.toPx(size, this)
        }
    val bottomRight =
        if (isLtr) {
            shape.bottomEnd.toPx(size, this)
        } else {
            shape.bottomStart.toPx(size, this)
        }
    val bottomLeft =
        if (isLtr) {
            shape.bottomStart.toPx(size, this)
        } else {
            shape.bottomEnd.toPx(size, this)
        }
    return floatArrayOf(
        topLeft.fastCoerceAtMost(maxRadius),
        topRight.fastCoerceAtMost(maxRadius),
        bottomRight.fastCoerceAtMost(maxRadius),
        bottomLeft.fastCoerceAtMost(maxRadius),
    )
}
