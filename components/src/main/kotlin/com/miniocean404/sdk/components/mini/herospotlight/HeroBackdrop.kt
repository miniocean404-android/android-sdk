package com.miniocean404.sdk.components.mini.herospotlight

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.weui.ext.weNavigationBarInsets
import kotlin.math.roundToInt

private const val HERO_BACKDROP_MAX_SATURATION = 0.14f

private const val HERO_BACKDROP_LIGHT_VALUE = 0.96f

private const val HERO_BACKDROP_DARK_VALUE = 0.24f

private const val HERO_BACKDROP_ANIMATION_MILLIS = 200

/**
 * 把海报种子色收成页面背景：饱和度不超过 0.14，明度在浅色为 0.96、深色为 0.24。
 */
public fun heroBackdropSurface(
    seed: Color,
    isDark: Boolean,
): Color {
    val hsv = colorToHsv(seed)
    hsv[1] = hsv[1].coerceAtMost(HERO_BACKDROP_MAX_SATURATION)
    hsv[2] = if (isDark) HERO_BACKDROP_DARK_VALUE else HERO_BACKDROP_LIGHT_VALUE
    return hsvToColor(hsv)
}

/**
 * 首页大卡和它身后的页面背景。停在某一页后，背景在 200ms 内变成这张海报的浅色，
 * 大卡下沿用同一颜色渐变褪进去。
 *
 * [content] 画在大卡下面，和它一起滚动。
 */
@Composable
public fun <T> HeroSpotlightBackdrop(
    items: List<T>,
    seedColor: (T) -> Color,
    poster: @Composable (T) -> Unit,
    title: (T) -> String,
    modifier: Modifier = Modifier,
    subtitle: (T) -> String? = { null },
    onItemClick: (T) -> Unit = {},
    content: LazyListScope.() -> Unit = {},
) {
    if (items.isEmpty()) {
        Box(
            modifier
                .fillMaxSize()
                .background(MiniTheme.colors.background),
        )
        return
    }
    HeroSpotlightBackdropContent(
        items = items,
        seedColor = seedColor,
        poster = poster,
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        onItemClick = onItemClick,
        content = content,
    )
}

@Composable
private fun <T> HeroSpotlightBackdropContent(
    items: List<T>,
    seedColor: (T) -> Color,
    poster: @Composable (T) -> Unit,
    title: (T) -> String,
    modifier: Modifier,
    subtitle: (T) -> String?,
    onItemClick: (T) -> Unit,
    content: LazyListScope.() -> Unit,
) {
    var settled by remember(items) { mutableStateOf(items.first()) }
    val shown = if (items.any { it == settled }) settled else items.first()
    val surface by animateColorAsState(
        targetValue = heroBackdropSurface(seedColor(shown), MiniTheme.isDark),
        animationSpec = tween(HERO_BACKDROP_ANIMATION_MILLIS),
        label = "heroBackdrop",
    )
    val navigationBar = weNavigationBarInsets().asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier =
            modifier
                .fillMaxSize()
                .background(surface),
        contentPadding = PaddingValues(bottom = navigationBar + 24.dp),
    ) {
        item(key = "hero") {
            HeroSpotlight(
                items = items,
                poster = poster,
                title = title,
                subtitle = subtitle,
                backdropColor = surface,
                onItemClick = onItemClick,
                onPageSettled = { settled = it },
            )
        }
        content()
    }
}

internal fun colorToHsv(color: Color): FloatArray {
    val red = (color.red * 255f).roundToInt().coerceIn(0, 255)
    val green = (color.green * 255f).roundToInt().coerceIn(0, 255)
    val blue = (color.blue * 255f).roundToInt().coerceIn(0, 255)
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val hsv = FloatArray(3)
    hsv[2] = max / 255f
    if (max == 0 || max == min) {
        hsv[0] = 0f
        hsv[1] = 0f
        return hsv
    }
    hsv[1] = (max - min) / max.toFloat()
    val hue =
        when (max) {
            red -> (green - blue) / (max - min).toFloat()
            green -> 2f + (blue - red) / (max - min).toFloat()
            else -> 4f + (red - green) / (max - min).toFloat()
        } * 60f
    hsv[0] = if (hue < 0f) hue + 360f else hue
    return hsv
}

internal fun hsvToColor(hsv: FloatArray): Color {
    val hue = ((hsv[0] % 360f) + 360f) % 360f
    val saturation = hsv[1].coerceIn(0f, 1f)
    val value = hsv[2].coerceIn(0f, 1f)
    if (saturation == 0f) {
        return Color(value, value, value)
    }
    val sector = hue / 60f
    val index = sector.toInt()
    val fraction = sector - index
    val fadeDown = value * (1f - saturation * fraction)
    val fadeUp = value * (1f - saturation * (1f - fraction))
    val washed = value * (1f - saturation)
    val (red, green, blue) =
        when (index) {
            0 -> Triple(value, fadeUp, washed)
            1 -> Triple(fadeDown, value, washed)
            2 -> Triple(washed, value, fadeUp)
            3 -> Triple(washed, fadeDown, value)
            4 -> Triple(fadeUp, washed, value)
            else -> Triple(value, washed, fadeDown)
        }
    return Color(red, green, blue)
}
