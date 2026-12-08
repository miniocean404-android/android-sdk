package com.miniocean404.sdk.player.ui.music

import android.graphics.ColorMatrixColorFilter
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import android.graphics.RenderEffect as AndroidRenderEffect

/** 音乐顶栏的玻璃参数。模糊范围为 0–40 dp，折射为 0–30 dp，透明度为 0–1。 */
public data class MusicGlassConfig(
    public val enabled: Boolean,
    public val blurDp: Float,
    public val distortionDp: Float,
    public val translucency: Float,
    public val dispersion: Boolean,
) {
    init {
        require(blurDp in 0f..40f) { "音乐玻璃的模糊半径必须在 0 到 40 dp 之间" }
        require(distortionDp in 0f..30f) { "音乐玻璃的折射半径必须在 0 到 30 dp 之间" }
        require(translucency in 0f..1f) { "音乐玻璃的透明度必须在 0 到 1 之间" }
    }
}

internal class MusicGlassBackdrop(
    val layer: GraphicsLayer,
) {
    var origin by mutableStateOf(Offset.Zero)
    var recorded by mutableStateOf(false)
}

/** 只记录音乐页内的 Compose 封面背景。视频继续使用其原生渲染表面及控制层遮罩。 */
internal fun Modifier.recordMusicGlassBackdrop(backdrop: MusicGlassBackdrop): Modifier =
    onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent {
            if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                backdrop.layer.record { this@drawWithContent.drawContent() }
                drawLayer(backdrop.layer)
                backdrop.recorded = true
            } else {
                drawContent()
            }
        }

@Composable
internal fun Modifier.musicGlassSurface(
    backdrop: MusicGlassBackdrop?,
    shape: Shape,
    config: MusicGlassConfig,
): Modifier {
    val fallback = MaterialTheme.colorScheme.surfaceBright
    if (backdrop == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return clip(shape).background(fallback)
    }

    val sample = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    var pressed by remember { mutableStateOf(false) }
    val pressure by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f, visibilityThreshold = 0.001f),
        label = "musicGlassPress",
    )
    val dark = isSystemInDarkTheme()
    val tint = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f * (1f - config.translucency))
    return onGloballyPositioned { origin = it.positionInRoot() }
        .graphicsLayer {
            val growth = 4.dp.toPx() * pressure
            if (size.minDimension > 0f) {
                scaleX = 1f + growth / size.maxDimension
                scaleY = 1f + growth / size.height
            }
        }.shadow(
            elevation = 8.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.2f else 0.1f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.2f else 0.1f),
        ).clip(shape)
        .border(0.5.dp, Color.White.copy(alpha = 0.32f), shape)
        .drawWithCache {
            val blur = config.blurDp.dp.toPx()
            val distortion =
                config.distortionDp.dp
                    .toPx()
                    .coerceAtMost(size.minDimension / 2f)
            // 留出按按钮裁切前的取样边缘，避免模糊和色散从透明像素取色。
            val padding = ceil(blur * 2f + distortion * 2f).toInt()
            val sampleSize = IntSize(size.width.toInt() + padding * 2, size.height.toInt() + padding * 2)
            val effect = if (size.minDimension > 0f) musicGlassEffect(size, padding, blur, distortion, config) else null
            onDrawWithContent {
                if (effect == null || !backdrop.recorded || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    drawRect(fallback)
                } else {
                    val offset = backdrop.origin - origin
                    sample.record(sampleSize) {
                        translate(offset.x + padding, offset.y + padding) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    sample.renderEffect = effect
                    sample.topLeft = IntOffset(-padding, -padding)
                    drawLayer(sample)
                    drawRect(tint)
                    drawRect(Color.White.copy(alpha = 0.12f * pressure))
                }
                drawContent()
            }
        }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                try {
                    waitForUpOrCancellation()
                } finally {
                    pressed = false
                }
            }
        }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun musicGlassEffect(
    size: Size,
    padding: Int,
    blur: Float,
    distortion: Float,
    config: MusicGlassConfig,
): RenderEffect {
    val opaque = (0.5f - config.translucency).coerceAtLeast(0f)
    val saturation = 1.5f - (config.translucency - 0.5f).coerceAtLeast(0f)
    val contrast = 1f - opaque * 0.25f
    val bias = (0.5f - contrast * 0.5f + opaque * 0.12f) * 255f
    val red = 0.213f * (1f - saturation) * contrast
    val green = 0.715f * (1f - saturation) * contrast
    val blue = 0.072f * (1f - saturation) * contrast
    val diagonal = saturation * contrast
    val filter =
        ColorMatrixColorFilter(
            floatArrayOf(
                red + diagonal,
                green,
                blue,
                0f,
                bias,
                red,
                green + diagonal,
                blue,
                0f,
                bias,
                red,
                green,
                blue + diagonal,
                0f,
                bias,
                0f,
                0f,
                0f,
                1f,
                0f,
            ),
        )
    val color = AndroidRenderEffect.createColorFilterEffect(filter)
    val blurred =
        if (blur > 0f) AndroidRenderEffect.createBlurEffect(blur, blur, color, Shader.TileMode.CLAMP) else color
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && distortion > 0f) {
        AndroidRenderEffect.createChainEffect(musicGlassLens(size, padding, distortion, config.dispersion), blurred)
    } else {
        blurred
    }.asComposeRenderEffect()
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun musicGlassLens(
    size: Size,
    padding: Int,
    distortion: Float,
    dispersion: Boolean,
): AndroidRenderEffect {
    val shader =
        RuntimeShader(MUSIC_GLASS_LENS).apply {
            setFloatUniform("halfSize", size.width / 2f, size.height / 2f)
            setFloatUniform("padding", padding.toFloat())
            setFloatUniform("distortion", distortion)
            setFloatUniform("dispersion", if (dispersion) 1f else 0f)
        }
    return AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
}

private const val MUSIC_GLASS_LENS = """
    uniform shader content;
    uniform float2 halfSize;
    uniform float padding;
    uniform float distortion;
    uniform float dispersion;

    half4 main(float2 point) {
        float2 centered = point - padding - halfSize;
        float radius = min(halfSize.x, halfSize.y);
        float2 spine = halfSize - radius;
        float2 normal = centered - clamp(centered, -spine, spine);
        float normalLength = length(normal);
        float edge = radius - normalLength;
        if (edge >= distortion || normalLength <= 0.001) return content.eval(point);
        float band = clamp(1.0 - edge / distortion, 0.0, 1.0);
        float2 shift = (normal / normalLength) * (1.0 - sqrt(1.0 - band * band)) * distortion;
        float2 refracted = point - shift;
        half4 base = content.eval(refracted);
        if (dispersion == 0.0) return base;
        float dispersionStrength = (centered.x / halfSize.x) * (centered.y / halfSize.y);
        float2 split = shift * dispersionStrength;
        return half4(content.eval(refracted + split).r, base.g, content.eval(refracted - split).b, base.a);
    }
"""
