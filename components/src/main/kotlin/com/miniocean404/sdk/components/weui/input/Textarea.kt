// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.divider.WeDivider

/**
 * WeUI 多行输入框。
 *
 * @param value 当前文本；`null` 按空串显示
 * @param label 左侧标签
 * @param placeholder 占位文案
 * @param disabled 是否只读
 * @param labelWidth 标签宽度
 * @param max 最大字符数
 * @param topBorder 是否在顶部画分割线
 * @param onChange 文本变化
 */
@Composable
public fun WeTextarea(
    value: String?,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    disabled: Boolean = false,
    labelWidth: Dp = 68.dp,
    max: Int? = null,
    topBorder: Boolean = false,
    onChange: ((String) -> Unit)? = null,
) {
    val localValue = value ?: ""

    Column {
        if (topBorder) {
            WeDivider()
        }
        Row(
            modifier = modifier.padding(vertical = 16.dp),
        ) {
            if (label?.isNotEmpty() == true) {
                Text(
                    text = label,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 16.sp,
                    modifier = Modifier.width(labelWidth),
                )
                Spacer(modifier = Modifier.width(16.dp))
            }
            BasicTextField(
                value = localValue,
                onValueChange = { text ->
                    onChange?.apply {
                        if (max != null && text.length > max) {
                            invoke(text.take(max))
                        } else {
                            invoke(text)
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                readOnly = disabled,
                textStyle =
                    TextStyle(
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 16.sp,
                    ),
                minLines = 3,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            ) { innerTextField ->
                Box {
                    innerTextField()

                    if (localValue.isEmpty() && placeholder?.isNotEmpty() == true) {
                        Text(
                            text = placeholder,
                            color = MaterialTheme.colorScheme.onSecondary,
                            fontSize = 16.sp,
                        )
                    }

                    max?.let {
                        Text(
                            text = "${localValue.length}/$it",
                            color = MaterialTheme.colorScheme.onSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }
            }
        }
        WeDivider()
    }
}
