// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.refreshview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.loading.WeLoading
import kotlinx.coroutines.launch

/**
 * 下拉刷新容器。
 *
 * @param onRefresh 刷新任务
 * @param content 被刷新内容
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
public fun WeRefreshView(
    modifier: Modifier = Modifier,
    onRefresh: (suspend () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val coroutineScope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    val refreshingTips = getRefreshingTips(isRefreshing, state)

    val handleRefresh: () -> Unit = {
        isRefreshing = true
        coroutineScope.launch {
            onRefresh?.invoke()
            isRefreshing = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            WeLoading(isRotating = isRefreshing)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = refreshingTips,
                color = MaterialTheme.colorScheme.onSecondary,
                fontSize = 14.sp,
            )
        }

        Box(
            modifier =
                Modifier
                    .pullToRefresh(isRefreshing, state, onRefresh = handleRefresh)
                    .graphicsLayer {
                        val positionalThreshold = PullToRefreshDefaults.PositionalThreshold.roundToPx()
                        translationY = state.distanceFraction * positionalThreshold
                    },
        ) {
            content()
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun getRefreshingTips(
    isRefreshing: Boolean,
    state: PullToRefreshState,
): String =
    when {
        isRefreshing -> "刷新中..."
        state.distanceFraction > 1.0f -> "释放立即刷新"
        state.distanceFraction > 0f -> "继续下拉执行刷新"
        else -> "下拉刷新"
    }
