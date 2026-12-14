package com.miniocean404.sdk.components.mini.herospotlight

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.mini.Text
import kotlin.math.roundToInt

private const val HERO_PAGES_PER_SET = 100_000

private const val HERO_HEIGHT_RATIO = 0.58f

private val HeroMinHeight = 360.dp

private val HeroMaxHeight = 560.dp

private val HeroFadeStops =
    arrayOf(
        0.45f to 0f,
        0.55f to 0.22f,
        0.65f to 0.47f,
        0.75f to 0.70f,
        0.85f to 0.90f,
        0.93f to 0.975f,
        1f to 1f,
    )

private val HeroTitleStyle =
    TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.W800,
    )

private val HeroSubtitleStyle =
    TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
    )

/**
 * 首页大卡高度：屏高的 58%，限制在 360dp 到 560dp。
 */
public fun heroSpotlightHeight(screenHeightDp: Int): Dp = (screenHeightDp * HERO_HEIGHT_RATIO).dp.coerceIn(HeroMinHeight, HeroMaxHeight)

/**
 * 移动端首页大卡轮播。左右无限滑动，底部标题叠在向页面背景褪去的海报上。
 *
 * 海报由 [poster] 绘制。列表为空时不占位。
 *
 * @param items 轮播数据
 * @param poster 每页海报
 * @param title 标题
 * @param subtitle 标题下方的一行说明，空白则不显示
 * @param backdropColor 底部渐变要融入的页面背景色
 * @param fadeToBackdrop 为 true 时海报自身向透明褪去，由背后的背景透出来
 * @param onItemClick 点击当前页
 * @param onPageSettled 某一页停止滑动后回调
 */
@Composable
public fun <T> HeroSpotlight(
    items: List<T>,
    poster: @Composable (T) -> Unit,
    title: (T) -> String,
    modifier: Modifier = Modifier,
    subtitle: (T) -> String? = { null },
    backdropColor: Color = MiniTheme.colors.background,
    fadeToBackdrop: Boolean = false,
    onItemClick: (T) -> Unit = {},
    onPageSettled: (T) -> Unit = {},
) {
    if (items.isEmpty()) return
    HeroSpotlightPager(
        items = items,
        poster = poster,
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        backdropColor = backdropColor,
        fadeToBackdrop = fadeToBackdrop,
        onItemClick = onItemClick,
        onPageSettled = onPageSettled,
    )
}

@Composable
private fun <T> HeroSpotlightPager(
    items: List<T>,
    poster: @Composable (T) -> Unit,
    title: (T) -> String,
    modifier: Modifier,
    subtitle: (T) -> String?,
    backdropColor: Color,
    fadeToBackdrop: Boolean,
    onItemClick: (T) -> Unit,
    onPageSettled: (T) -> Unit,
) {
    val count = items.size
    val loops = count > 1
    val pagerState =
        rememberPagerState(
            initialPage = if (loops) count * (HERO_PAGES_PER_SET / 2) else 0,
            pageCount = { if (loops) count * HERO_PAGES_PER_SET else 1 },
        )
    val screenHeightDp =
        with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.height
                .toDp()
                .value
                .roundToInt()
        }
    val heroHeight = heroSpotlightHeight(screenHeightDp)
    val current = items[pagerState.currentPage % count]
    val settledItems by rememberUpdatedState(items)
    val settledCallback by rememberUpdatedState(onPageSettled)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val list = settledItems
            if (list.isNotEmpty()) settledCallback(list[page % list.size])
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(heroHeight),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { page ->
            val item = items[page % count]
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(if (fadeToBackdrop) Modifier.heroFadeToTransparent() else Modifier)
                        .clickable { onItemClick(item) },
            ) {
                poster(item)
                if (!fadeToBackdrop) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(backdropFade(backdropColor)),
                    )
                }
            }
        }
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HeroSpotlightCaption(
                title = title(current),
                subtitle = subtitle(current),
            )
            if (count > 1) {
                HeroSpotlightDots(
                    count = count,
                    selected = pagerState.currentPage % count,
                )
            }
        }
    }
}

private fun Modifier.heroFadeToTransparent(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush =
                    Brush.verticalGradient(
                        *HeroFadeStops
                            .map { (position, alpha) ->
                                position to Color.White.copy(alpha = 1f - alpha)
                            }.toTypedArray(),
                    ),
                blendMode = BlendMode.DstIn,
            )
        }

private fun backdropFade(color: Color): Brush =
    Brush.verticalGradient(
        *HeroFadeStops
            .map { (position, alpha) -> position to color.copy(alpha = alpha) }
            .toTypedArray(),
    )

@Composable
private fun HeroSpotlightCaption(
    title: String,
    subtitle: String?,
) {
    val foreground = MiniTheme.colors.foreground
    Text(
        text = title,
        style = HeroTitleStyle,
        color = foreground,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
    )
    if (!subtitle.isNullOrBlank()) {
        Text(
            text = subtitle,
            style = HeroSubtitleStyle,
            color = foreground,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 24.dp, end = 24.dp),
        )
    }
}

@Composable
private fun HeroSpotlightDots(
    count: Int,
    selected: Int,
) {
    val foreground = MiniTheme.colors.foreground
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val active = index == selected
            Box(
                modifier =
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(width = if (active) 18.dp else 6.dp, height = 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) foreground else foreground.copy(alpha = 0.24f)),
            )
        }
    }
}
