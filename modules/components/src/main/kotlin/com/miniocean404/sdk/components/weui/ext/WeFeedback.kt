// Mini Tool extension on top of WeUI components (not from WeUI upstream).
package com.miniocean404.sdk.components.weui.ext

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.weui.divider.WeDivider
import com.miniocean404.sdk.components.weui.progress.WeProgress
import com.miniocean404.sdk.components.weui.toast.ToastIcon
import com.miniocean404.sdk.components.weui.toast.WeToast
import kotlin.time.Duration.Companion.milliseconds

/**
 * 横向进度条，入参为 0 到 1 的完成比例。
 *
 * @param progress 完成比例
 */
@Composable
public fun WeProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    WeProgress(
        percent = progress.coerceIn(0f, 1f) * 100f,
        modifier = modifier.fillMaxWidth(),
        height = 6.dp,
        trackHeight = 6.dp,
        formatter = null,
    )
}

/**
 * 提示消息。WeUI [WeToast] 的语义化包装。
 *
 * @param message 消息；`null` 时隐藏
 * @param onDismiss 关闭事件
 * @param tone 语义色调
 */
@Composable
public fun WeSnackbar(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    tone: WeTagTone = WeTagTone.Neutral,
) {
    WeToast(
        visible = message != null,
        title = message.orEmpty(),
        modifier = modifier,
        icon =
            when (tone) {
                WeTagTone.Success -> ToastIcon.SUCCESS
                WeTagTone.Destructive, WeTagTone.Warning -> ToastIcon.FAIL
                else -> ToastIcon.NONE
            },
        duration = 1500.milliseconds,
        onClose = onDismiss,
    )
}

/**
 * WeUI 分割线。
 */
@Composable
public fun WeDividerLine(modifier: Modifier = Modifier) {
    WeDivider(modifier = modifier.fillMaxWidth())
}
