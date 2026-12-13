package com.miniocean404.sdk.components.avbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val HERO_CAROUSEL_PAGES_PER_SET = 100_000

private const val HERO_CAROUSEL_HEIGHT_RATIO = 0.58f

private val HeroCarouselMinHeight = 360.dp

private val HeroCarouselMaxHeight = 560.dp

/**
 * 轮播纵向渐变 stops 表:position 为高度比例(0 顶 1 底),alpha 为渐变终点的不透明度。
 * 供 [heroFadeMask] 打孔与 [HeroFadeScrim] 叠层共用,调用方也可基于它自建渐变。
 */
public val HeroFadeStops: Array<Pair<Float, Float>> =
    arrayOf(
        0.45f to 0f,
        0.55f to 0.22f,
        0.65f to 0.47f,
        0.75f to 0.70f,
        0.85f to 0.90f,
        0.93f to 0.975f,
        1f to 1f,
    )

/**
 * 轮播推荐高度:随屏幕高度缩放(比例 0.58),并夹在 [HeroCarouselMinHeight] 与
 * [HeroCarouselMaxHeight] 之间。
 *
 * @param screenHeightDp 屏幕高度(dp)
 */
public fun heroCarouselHeight(screenHeightDp: Int): Dp =
    (screenHeightDp * HERO_CAROUSEL_HEIGHT_RATIO)
        .dp
        .coerceIn(HeroCarouselMinHeight, HeroCarouselMaxHeight)

/**
 * 纵向渐变打孔遮罩:按 [HeroFadeStops] 自上而下由透到实,以 DstIn 混合把内容
 * 下半部"擦透",用于让图片无缝融入下方同色背景。需配合离屏合成使用,内部已处理。
 */
public fun Modifier.heroFadeMask(): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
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

/**
 * 纵向渐变叠层:按 [HeroFadeStops] 用 [color] 从上到下加深,铺满父容器,
 * 盖在图片上方模拟"融入背景"的效果。
 *
 * @param scrimColor 渐变基色,通常传背景容器色
 */
@Composable
public fun HeroFadeScrim(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        *HeroFadeStops
                            .map { (position, alpha) -> position to color.copy(alpha = alpha) }
                            .toTypedArray(),
                    ),
                ),
    )
}

/**
 * 伪无限轮播:横向 pager + 底部指示点,每页内容由 [pageContent] 槽位提供,
 * 与具体业务(图片加载、海报解析等)解耦,可移植到其他项目。
 *
 * 两种"融底"模式二选一:
 * - [fadeToMask] = true:每页内容经 [heroFadeMask] 打孔,露出下层真实背景;
 * - [fadeToMask] = false:每页内容上叠 [HeroFadeScrim]([scrimColor]),视觉上融入纯色背景。
 *
 * @param items      轮播数据;为空时不渲染
 * @param scrimColor 渐变基色(fadeToMask = false 时使用)
 * @param onItemClick 点击某页时回调,携带该页数据
 * @param onSettledItem 页面停靠(含首次组合)时回调,携带停靠页数据与页码;翻页动画结束后触发一次
 * @param pageContent 每页内容槽位,携带该页数据
 * @param height     轮播高度,不传则按屏幕高度自适应([heroCarouselHeight])
 * @param fadeToMask 是否用打孔遮罩融入背景(见上)
 * @param caption    底部文案槽位,跟随当前停留页(拖动中实时切换),携带该页数据;不传则无文案
 */
@Composable
public fun <T> HeroCarousel(
    items: List<T>,
    scrimColor: Color,
    onItemClick: (T) -> Unit,
    onSettledItem: (item: T, page: Int) -> Unit,
    pageContent: @Composable BoxScope.(T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = heroCarouselHeight(LocalConfiguration.current.screenHeightDp),
    fadeToMask: Boolean = false,
    caption: (@Composable (T) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val count = items.size
    val pagerState =
        rememberPagerState(
            initialPage = count * (HERO_CAROUSEL_PAGES_PER_SET / 2),
            pageCount = { count * HERO_CAROUSEL_PAGES_PER_SET },
        )
    val current = items[pagerState.currentPage % count]

    LaunchedEffect(pagerState, items) {
        snapshotFlow { pagerState.settledPage }.collect { settledPage ->
            onSettledItem(items[settledPage % count], settledPage % count)
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height),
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
                        .then(if (fadeToMask) Modifier.heroFadeMask() else Modifier)
                        .clickable { onItemClick(item) },
            ) {
                pageContent(item)
                if (!fadeToMask) {
                    HeroFadeScrim(scrimColor)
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
            caption?.invoke(current)
            if (count > 1) {
                HeroCarouselDots(
                    count = count,
                    selected = pagerState.currentPage % count,
                )
            }
        }
    }
}

@Composable
private fun HeroCarouselDots(
    count: Int,
    selected: Int,
) {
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
                        .background(
                            if (active) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
                            },
                        ),
            )
        }
    }
}
