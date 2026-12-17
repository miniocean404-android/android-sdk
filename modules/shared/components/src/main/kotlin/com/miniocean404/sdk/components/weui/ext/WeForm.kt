// Mini Tool extension on top of WeUI components (not from WeUI upstream).
package com.miniocean404.sdk.components.weui.ext

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.mini.MiniSpacing
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.weui.input.WeInput
import com.miniocean404.sdk.components.weui.searchbar.WeSearchBar

/**
 * 表单输入框：标签在上方，输入主体使用 WeUI [WeInput]。
 *
 * @param value 当前文本
 * @param onValueChange 文本变化
 * @param placeholder 占位文案
 * @param label 上方标签
 * @param singleLine 是否单行
 * @param isError 是否错误态
 * @param keyboardType 键盘类型
 * @param imeAction 输入法动作
 * @param onImeAction 输入法动作回调
 * @param minLines 最少行数
 * @param enabled 是否可编辑
 * @param visualTransformation 文本变换
 */
@Composable
public fun WeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    label: String? = null,
    singleLine: Boolean = true,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
    minLines: Int = 1,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val focusManager = LocalFocusManager.current
    androidx.compose.foundation.layout.Column(modifier) {
        if (label != null) {
            WeText(
                text = label,
                style = MiniTheme.typography.label,
                color = MiniTheme.colors.mutedForeground,
                modifier = Modifier.padding(bottom = MiniSpacing.xs),
            )
        }
        WeInput(
            value = value,
            modifier = Modifier.fillMaxWidth(),
            label = null,
            placeholder = placeholder,
            disabled = !enabled,
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = imeAction,
                ),
            keyboardActions =
                KeyboardActions(
                    onAny = {
                        if (onImeAction != null) onImeAction() else focusManager.clearFocus()
                    },
                ),
            onChange = onValueChange,
            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            minLines = minLines,
            visualTransformation = visualTransformation,
            isError = isError,
        )
    }
}

/**
 * 密码输入框。
 */
@Composable
public fun WePasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    WeInput(
        value = value,
        onChange = onValueChange,
        modifier = modifier,
        label = label,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation(),
    )
}

/**
 * 搜索框。输入即时回调。
 *
 * @param value 当前关键词
 * @param onValueChange 关键词变化
 * @param placeholder 占位文案
 * @param onClear 清除回调
 */
@Composable
public fun WeSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索",
    onClear: () -> Unit = { onValueChange("") },
) {
    WeSearchBar(
        value = value,
        modifier = modifier.fillMaxWidth(),
        placeholder = placeholder,
        onChange = onValueChange,
        onClear = onClear,
    )
}
