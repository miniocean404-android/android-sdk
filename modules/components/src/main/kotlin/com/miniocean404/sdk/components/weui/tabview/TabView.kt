// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.tabview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.utils.clickableWithoutRipple
import kotlinx.coroutines.launch

/**
 * 选项卡视图。
 *
 * @param options 选项卡标题
 * @param pagerState 分页状态
 * @param containerColor 标签栏背景
 * @param content 每页内容
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
public fun WeTabView(
    options: List<String>,
    modifier: Modifier = Modifier,
    pagerState: PagerState =
        rememberPagerState {
            options.size
        },
    containerColor: Color = TabRowDefaults.secondaryContainerColor,
    content: @Composable PagerScope.(Int) -> Unit,
) {
    Column {
        TabBar(pagerState, options, containerColor)
        HorizontalPager(
            state = pagerState,
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(modifier),
        ) { index ->
            content(index)
        }
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun TabBar(
    pagerState: PagerState,
    options: List<String>,
    containerColor: Color,
) {
    val coroutineScope = rememberCoroutineScope()

    SecondaryScrollableTabRow(
        selectedTabIndex = pagerState.currentPage,
        containerColor = containerColor,
        edgePadding = 0.dp,
        indicator = {
            TabRowDefaults.SecondaryIndicator(
                modifier =
                    Modifier.tabIndicatorOffset(
                        selectedTabIndex = pagerState.currentPage,
                    ),
                height = 2.5.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        },
        divider = {},
    ) {
        options.forEachIndexed { index, item ->
            val selected = index == pagerState.currentPage
            Text(
                text = item,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSecondary
                    },
                fontSize = 15.sp,
                modifier =
                    Modifier
                        .clickableWithoutRipple {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        }.padding(horizontal = 26.dp, vertical = 14.dp),
            )
        }
    }
}
