// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.swiper

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 轮播图。
 *
 * @param options 轮播数据
 * @param state 分页状态
 * @param contentPadding 页面内边距
 * @param pageSpacing 页面间距
 * @param autoplay 是否自动播放
 * @param interval 自动播放间隔
 * @param indicator 指示器
 * @param content 每页内容
 */
@Composable
public fun <T> WeSwiper(
    options: List<T>,
    modifier: Modifier = Modifier,
    state: PagerState =
        rememberPagerState {
            options.size
        },
    contentPadding: PaddingValues = PaddingValues(0.dp),
    pageSpacing: Dp = 0.dp,
    autoplay: Boolean = true,
    interval: Long = 3000,
    indicator: (@Composable BoxScope.(count: Int, current: Int) -> Unit)? = { count, current ->
        WeSwiperDefaults.Indicator(
            count = count,
            current = current,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = (-10).dp),
        )
    },
    content: @Composable (PagerScope.(Int, T) -> Unit),
) {
    if (autoplay && options.size > 1) {
        LaunchedEffect(state.settledPage) {
            delay(interval)
            val targetPage = (state.currentPage + 1) % state.pageCount
            state.animateScrollToPage(targetPage)
        }
    }

    Box {
        HorizontalPager(
            state = state,
            modifier = modifier,
            contentPadding = contentPadding,
            pageSpacing = pageSpacing,
        ) { index ->
            content(index, options[index])
        }

        if (indicator != null) {
            indicator(options.size, state.currentPage)
        }
    }
}

public object WeSwiperDefaults {
    @Composable
    public fun Indicator(
        count: Int,
        current: Int,
        modifier: Modifier = Modifier,
    ) {
        Row(
            modifier =
                modifier
                    .width((count * 16).dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.2f)),
        ) {
            val offsetX by animateDpAsState(
                targetValue = (current * 16).dp,
                label = "OffsetAnimation",
            )
            Box(
                Modifier
                    .width(16.dp)
                    .height(3.dp)
                    .offset { IntOffset(offsetX.roundToPx(), 0) }
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White),
            )
        }
    }
}
