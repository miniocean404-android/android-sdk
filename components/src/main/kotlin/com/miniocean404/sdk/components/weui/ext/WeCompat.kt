// Mini Tool extension on top of WeUI components (not from WeUI upstream).
package com.miniocean404.sdk.components.weui.ext

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.mini.MiniIcon
import com.miniocean404.sdk.components.mini.MiniIconView
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.weui.popup.WePopup

/**
 * WeUI 图标渲染。当前沿用项目自绘图标资源，交互与着色走 WeUI 主题。
 *
 * @param icon 图标类型
 * @param contentDescription 无障碍描述
 * @param tint 线条颜色
 * @param size 图标边长
 */
@Composable
public fun WeIconView(
    icon: MiniIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = MiniTheme.colors.foreground,
    size: Dp = 20.dp,
) {
    MiniIconView(
        icon = icon,
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
        size = size,
    )
}

/**
 * 底部面板，直接使用 WeUI [WePopup]。
 *
 * @param visible 是否显示
 * @param onDismiss 关闭事件
 * @param content 面板内容
 */
@Composable
public fun WeBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    WePopup(
        visible = visible,
        padding = PaddingValues(24.dp),
        onClose = onDismiss,
        content = content,
    )
}
