// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.checkbox

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable

public data class CheckboxOption<T>(
    val label: String,
    val value: T,
    val disabled: Boolean = false,
)

/**
 * 多选框组。
 *
 * @param options 可选项
 * @param values 已选中的值
 * @param disabled 是否整体禁用
 * @param onChange 选中项变化
 */
@Composable
public fun <T> WeCheckboxGroup(
    options: List<CheckboxOption<T>>,
    values: List<T> = emptyList(),
    disabled: Boolean = false,
    onChange: ((values: List<T>) -> Unit)? = null,
) {
    Column {
        for (option in options) {
            WeCheckbox(
                label = option.label,
                checked = values.contains(option.value),
                enabled = !disabled && !option.disabled,
            ) {
                val newValues =
                    if (values.contains(option.value)) {
                        values.filter { it != option.value }
                    } else {
                        values + option.value
                    }
                onChange?.invoke(newValues)
            }
        }
    }
}
