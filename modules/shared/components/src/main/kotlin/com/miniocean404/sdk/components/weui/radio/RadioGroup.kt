// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.radio

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

public data class RadioOption<T>(
    val label: String,
    val value: T,
    val description: String? = null,
    val disabled: Boolean = false,
)

/**
 * 单选框组。
 *
 * @param options 可选项
 * @param value 当前选中的值
 * @param disabled 是否整体禁用
 * @param onChange 选中值变化
 */
@Composable
public fun <T> WeRadioGroup(
    options: List<RadioOption<T>>,
    modifier: Modifier = Modifier,
    value: T? = null,
    disabled: Boolean = false,
    onChange: ((value: T) -> Unit)? = null,
) {
    Column(modifier = modifier) {
        for (option in options) {
            WeRadio(
                label = option.label,
                description = option.description,
                checked = option.value == value,
                disabled = disabled || option.disabled,
            ) {
                onChange?.invoke(option.value)
            }
        }
    }
}
