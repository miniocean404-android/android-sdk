// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.picker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 单列滚动选择器。
 *
 * @param visible 是否显示
 * @param title 标题
 * @param range 选项
 * @param value 当前选中索引
 * @param onChange 选中变化
 * @param onCancel 取消事件
 */
@Composable
public fun WeSingleColumnPicker(
    visible: Boolean,
    title: String? = null,
    range: List<String>,
    value: Int,
    onChange: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    WePicker(
        visible = visible,
        ranges = arrayOf(range),
        values = arrayOf(value),
        title = title,
        onCancel = onCancel,
    ) {
        onChange(it.first())
    }
}

@Stable
public interface SingleColumnPickerState {
    public val visible: Boolean

    public fun show(
        title: String? = null,
        range: List<String>,
        value: Int,
        onChange: (Int) -> Unit,
    )

    public fun hide()
}

@Composable
public fun rememberSingleColumnPickerState(): SingleColumnPickerState {
    val state = remember { SingleColumnPickerStateImpl() }

    state.props?.let { props ->
        WeSingleColumnPicker(
            visible = state.visible,
            title = props.title,
            range = props.range,
            value = props.value,
            onChange = props.onChange,
            onCancel = { state.hide() },
        )
    }

    return state
}

private class SingleColumnPickerStateImpl : SingleColumnPickerState {
    override var visible by mutableStateOf(false)
    var props by mutableStateOf<SingleColumnPickerProps?>(null)
        private set

    override fun show(
        title: String?,
        range: List<String>,
        value: Int,
        onChange: (Int) -> Unit,
    ) {
        props = SingleColumnPickerProps(title, range, value, onChange)
        visible = true
    }

    override fun hide() {
        visible = false
    }
}

private data class SingleColumnPickerProps(
    val title: String? = null,
    val range: List<String>,
    val value: Int,
    val onChange: (Int) -> Unit,
)
