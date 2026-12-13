// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.miniocean404.sdk.components.weui.divider.WeDivider
import com.miniocean404.sdk.components.weui.theme.FontLinkColor

/**
 * 对话框。
 *
 * @param title 标题
 * @param content 内容
 * @param okText 确定按钮文字
 * @param cancelText 取消按钮文字
 * @param okColor 确定按钮颜色
 * @param onOk 确定事件
 * @param onCancel 取消事件；为 `null` 时只显示确定按钮
 * @param onDismiss 关闭事件
 */
@Composable
public fun WeDialog(
    title: String,
    content: String? = null,
    okText: String = "确定",
    cancelText: String = "取消",
    okColor: Color = FontLinkColor,
    onOk: () -> Unit,
    onCancel: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .fillMaxWidth(0.8f)
                    .background(MaterialTheme.colorScheme.onBackground),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                top = 32.dp,
                                bottom = if (content != null) 16.dp else 0.dp,
                                start = 24.dp,
                                end = 24.dp,
                            ),
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                if (content != null) {
                    Text(
                        text = content,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                        color = MaterialTheme.colorScheme.onSecondary,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
                WeDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (onCancel != null) {
                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .clickable(onClick = onCancel),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = cancelText,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Box(
                            modifier =
                                Modifier
                                    .size(0.5.dp, 56.dp)
                                    .background(MaterialTheme.colorScheme.outline),
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clickable(onClick = onOk),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = okText,
                            color = okColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 自定义内容对话框，保留调用方对内容区的完全控制。
 *
 * @param visible 是否显示
 * @param onDismiss 关闭事件
 * @param title 标题
 * @param content 自定义内容
 */
@Composable
public fun WeDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier =
                modifier
                    .fillMaxWidth(0.8f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.onBackground)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            content()
        }
    }
}

@Stable
public interface DialogState {
    public val visible: Boolean

    public fun show(
        title: String,
        content: String? = null,
        okText: String = "确定",
        cancelText: String = "取消",
        okColor: Color = FontLinkColor,
        closeOnAction: Boolean = true,
        onCancel: (() -> Unit)? = {},
        onOk: (() -> Unit)? = null,
    )

    public fun hide()
}

@Composable
public fun rememberDialogState(): DialogState {
    val state = remember { DialogStateImpl() }

    if (state.visible) {
        state.props?.let { props ->
            WeDialog(
                title = props.title,
                content = props.content,
                okText = props.okText,
                cancelText = props.cancelText,
                okColor = props.okColor,
                onOk = {
                    props.onOk?.invoke()
                    if (props.closeOnAction) {
                        state.hide()
                    }
                },
                onCancel =
                    if (props.onCancel != null) {
                        {
                            props.onCancel.invoke()
                            if (props.closeOnAction) {
                                state.hide()
                            }
                        }
                    } else {
                        null
                    },
                onDismiss = {
                    state.hide()
                },
            )
        }
    }

    return state
}

private class DialogStateImpl : DialogState {
    override var visible by mutableStateOf(false)
    var props by mutableStateOf<DialogProps?>(null)
        private set

    override fun show(
        title: String,
        content: String?,
        okText: String,
        cancelText: String,
        okColor: Color,
        closeOnAction: Boolean,
        onCancel: (() -> Unit)?,
        onOk: (() -> Unit)?,
    ) {
        props =
            DialogProps(
                title = title,
                content = content,
                okText = okText,
                cancelText = cancelText,
                okColor = okColor,
                closeOnAction = closeOnAction,
                onCancel = onCancel,
                onOk = onOk,
            )
        visible = true
    }

    override fun hide() {
        visible = false
    }
}

private data class DialogProps(
    val title: String,
    val content: String?,
    val okText: String,
    val cancelText: String,
    val okColor: Color,
    val closeOnAction: Boolean,
    val onCancel: (() -> Unit)?,
    val onOk: (() -> Unit)?,
)
