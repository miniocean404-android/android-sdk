// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.input

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.divider.WeDivider
import com.miniocean404.sdk.components.weui.utils.clickableWithoutRipple

/**
 * WeUI 输入框。
 *
 * @param value 当前文本；`null` 按空串显示
 * @param label 左侧标签
 * @param placeholder 占位文案
 * @param disabled 是否只读
 * @param labelWidth 标签宽度
 * @param textAlign 文本对齐
 * @param keyboardOptions 键盘配置
 * @param keyboardActions 键盘动作
 * @param onClick 点击输入框
 * @param onChange 文本变化
 */
@Composable
public fun WeInput(
    value: String?,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    disabled: Boolean = false,
    labelWidth: Dp = 68.dp,
    textAlign: TextAlign = TextAlign.Unspecified,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onClick: (() -> Unit)? = null,
    onChange: ((String) -> Unit)? = null,
    maxLines: Int = 1,
    minLines: Int = 1,
    visualTransformation: VisualTransformation? = null,
    isError: Boolean = false,
) {
    val localValue = value ?: ""

    Column {
        Row(
            modifier = modifier.heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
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
                onValueChange = {
                    onChange?.invoke(it)
                },
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp),
                readOnly = disabled,
                singleLine = maxLines == 1,
                minLines = minLines,
                maxLines = maxLines,
                textStyle =
                    TextStyle(
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 16.sp,
                        textAlign = textAlign,
                    ),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                visualTransformation =
                    visualTransformation ?: if (
                        keyboardOptions.keyboardType == KeyboardType.Password
                    ) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            ) { innerTextField ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .then(
                                onClick?.let {
                                    Modifier.clickableWithoutRipple { it() }
                                } ?: Modifier,
                            ),
                    contentAlignment =
                        when (textAlign) {
                            TextAlign.Center -> Alignment.Center
                            TextAlign.Right -> Alignment.CenterEnd
                            else -> Alignment.CenterStart
                        },
                ) {
                    innerTextField()
                    if (localValue.isEmpty() && placeholder?.isNotEmpty() == true) {
                        Text(
                            text = placeholder,
                            color = MaterialTheme.colorScheme.onSecondary,
                            fontSize = 16.sp,
                        )
                    }
                }
            }
        }
        WeDivider(
            modifier =
                if (isError) {
                    Modifier.background(MaterialTheme.colorScheme.error)
                } else {
                    Modifier
                },
        )
    }
}
