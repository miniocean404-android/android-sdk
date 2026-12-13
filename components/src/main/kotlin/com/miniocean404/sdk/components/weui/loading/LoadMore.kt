// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.loading

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.divider.WeDivider

public enum class LoadMoreType {
    LOADING,
    EMPTY_DATA,
    ALL_LOADED,
}

/**
 * 列表加载更多状态。
 */
@Composable
public fun WeLoadMore(
    modifier: Modifier = Modifier,
    type: LoadMoreType = LoadMoreType.LOADING,
    listState: LazyListState? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (type) {
            LoadMoreType.LOADING -> {
                WeLoading()
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "正在加载...",
                    color = MaterialTheme.colorScheme.onSecondary,
                    fontSize = 14.sp,
                )

                if (listState != null) {
                    LaunchedEffect(Unit) {
                        listState.scrollToItem(listState.layoutInfo.totalItemsCount)
                    }
                }
            }

            LoadMoreType.EMPTY_DATA -> {
                WeDivider(modifier = Modifier.weight(1f))
                Text(
                    text = "暂无数据",
                    color = MaterialTheme.colorScheme.onSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                WeDivider(modifier = Modifier.weight(1f))
            }

            LoadMoreType.ALL_LOADED -> {
                WeDivider(modifier = Modifier.weight(1f))
                Box(
                    modifier =
                        Modifier
                            .padding(horizontal = 8.dp)
                            .size(4.dp)
                            .background(MaterialTheme.colorScheme.outline, CircleShape),
                )
                WeDivider(modifier = Modifier.weight(1f))
            }
        }
    }
}
