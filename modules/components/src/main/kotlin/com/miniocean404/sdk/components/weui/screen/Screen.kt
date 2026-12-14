// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * WeUI 页面容器。
 *
 * @param title 标题
 * @param description 描述
 * @param padding 内容内边距
 * @param containerColor 页面背景
 * @param scrollEnabled 是否整体滚动
 * @param horizontalAlignment 内容横向对齐
 * @param verticalArrangement 内容纵向排列
 */
@Composable
public fun WeScreen(
    title: String,
    description: String,
    padding: PaddingValues = PaddingValues(16.dp),
    containerColor: Color = MaterialTheme.colorScheme.background,
    scrollEnabled: Boolean = true,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(containerColor)
                .statusBarsPadding()
                .then(
                    if (scrollEnabled) {
                        Modifier.verticalScroll(rememberScrollState())
                    } else {
                        Modifier
                    },
                ),
    ) {
        Column(Modifier.padding(40.dp)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 20.sp,
                lineHeight = 32.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSecondary,
                fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(30.dp))
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(padding),
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = verticalArrangement,
        ) {
            content()
        }
    }
}
