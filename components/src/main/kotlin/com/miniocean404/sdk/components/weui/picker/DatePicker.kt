// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.picker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import java.time.LocalDate

public enum class DateType {
    YEAR,
    MONTH,
    DAY,
}

/**
 * 日期选择器。
 *
 * @param visible 是否显示
 * @param value 初始日期
 * @param type 精确到年、月或日
 * @param start 最早日期
 * @param end 最晚日期
 * @param onCancel 取消事件
 * @param onChange 选择结果
 */
@Composable
public fun WeDatePicker(
    visible: Boolean,
    value: LocalDate? = null,
    type: DateType = DateType.DAY,
    start: LocalDate = LocalDate.now().minusYears(50),
    end: LocalDate = LocalDate.now().plusYears(10),
    onCancel: () -> Unit,
    onChange: (LocalDate) -> Unit,
) {
    require(end.isAfter(start) || end == start) {
        "Invalid date range: end ($end) must be after or equal start ($start)"
    }

    var rangesSource by rememberRangesSource(start, end, type)
    val currentRanges by rememberCurrentRanges(rangesSource)
    var currentValues by rememberCurrentValues(rangesSource, value, start, end)

    WePicker(
        visible = visible,
        ranges = currentRanges,
        values = currentValues,
        title = "选择日期",
        onCancel = onCancel,
        onColumnValueChange = { column, _, newValues ->
            handleColumnChange(rangesSource, newValues, column, start, end, type) {
                rangesSource = it
            }
        },
    ) {
        currentValues = it

        val date =
            LocalDate.of(
                rangesSource[0][it[0]],
                rangesSource.getOrNull(1)?.get(it[1]) ?: 1,
                rangesSource.getOrNull(2)?.get(it[2]) ?: 1,
            )
        onChange(date)
    }
}

private fun handleColumnChange(
    ranges: Array<List<Int>>,
    values: Array<Int>,
    column: Int = 0,
    start: LocalDate,
    end: LocalDate,
    type: DateType,
    onRangesChange: (Array<List<Int>>) -> Unit,
) {
    if (type == DateType.YEAR || column == 2) return

    val yearLastIndex = ranges.first().lastIndex
    val monthRange =
        if (values.first() == 0 && values.first() == yearLastIndex) {
            IntRange(start.monthValue, end.monthValue)
        } else {
            when (values.first()) {
                0 -> IntRange(start.monthValue, 12)
                yearLastIndex -> IntRange(1, end.monthValue)
                else -> IntRange(1, 12)
            }
        }
    ranges[1] = monthRange.toList()

    if (type == DateType.DAY) {
        ranges[1].getOrNull(values[1])?.let { month ->
            val dayRange =
                if (values.first() == yearLastIndex && start.monthValue == end.monthValue) {
                    IntRange(start.dayOfMonth, end.dayOfMonth)
                } else if (values.first() == 0 && month == start.monthValue) {
                    val days = LocalDate.now().withMonth(start.monthValue).lengthOfMonth()
                    IntRange(start.dayOfMonth, days)
                } else if (values.first() == yearLastIndex && month == end.monthValue) {
                    IntRange(1, end.dayOfMonth)
                } else {
                    val daysOfMonth = LocalDate.now().withMonth(ranges[1][values[1]]).lengthOfMonth()
                    IntRange(1, daysOfMonth)
                }
            ranges[2] = dayRange.toList()
        }
    }

    onRangesChange(ranges.copyOf())
}

@Composable
private fun rememberRangesSource(
    start: LocalDate,
    end: LocalDate,
    type: DateType,
): MutableState<Array<List<Int>>> =
    remember(start, end, type) {
        val options =
            arrayOf(
                IntRange(start.year, end.year).toList(),
                IntRange(1, 12).toList(),
                IntRange(1, 31).toList(),
            )

        mutableStateOf(
            when (type) {
                DateType.YEAR -> options.copyOfRange(0, 1)
                DateType.MONTH -> options.copyOfRange(0, 2)
                DateType.DAY -> options
            },
        )
    }

@Composable
private fun rememberCurrentRanges(ranges: Array<List<Int>>): State<Array<List<String>>> {
    val units = remember { arrayOf("年", "月", "日") }
    val currentRanges by rememberUpdatedState(newValue = ranges)

    return remember {
        derivedStateOf {
            currentRanges
                .mapIndexed { index, options ->
                    val unit = units[index]
                    options.map { it.toString() + unit }
                }.toTypedArray()
        }
    }
}

@Composable
private fun rememberCurrentValues(
    ranges: Array<List<Int>>,
    value: LocalDate?,
    start: LocalDate,
    end: LocalDate,
): MutableState<Array<Int>> =
    remember(ranges, value, start, end) {
        val finalValue = value ?: LocalDate.now()
        val initialValue =
            when {
                finalValue.isBefore(start) -> start
                finalValue.isAfter(end) -> end
                else -> finalValue
            }

        mutableStateOf(
            arrayOf(
                ranges.first().indexOf(initialValue.year),
                ranges.getOrNull(1)?.indexOf(initialValue.monthValue) ?: 0,
                ranges.getOrNull(2)?.indexOf(initialValue.dayOfMonth) ?: 0,
            ),
        )
    }

@Stable
public interface DatePickerState {
    public val visible: Boolean

    public fun show(
        value: LocalDate? = null,
        type: DateType = DateType.DAY,
        start: LocalDate = LocalDate.now().minusYears(50),
        end: LocalDate = LocalDate.now().plusYears(10),
        onChange: (LocalDate) -> Unit,
    )

    public fun hide()
}

@Composable
public fun rememberDatePickerState(): DatePickerState {
    val state = remember { DatePickerStateImpl() }

    state.props?.let { props ->
        WeDatePicker(
            visible = state.visible,
            value = props.value,
            type = props.type,
            start = props.start,
            end = props.end,
            onCancel = { state.hide() },
            onChange = props.onChange,
        )
    }

    return state
}

private class DatePickerStateImpl : DatePickerState {
    override var visible by mutableStateOf(false)
    var props by mutableStateOf<DatePickerProps?>(null)
        private set

    override fun show(
        value: LocalDate?,
        type: DateType,
        start: LocalDate,
        end: LocalDate,
        onChange: (LocalDate) -> Unit,
    ) {
        props = DatePickerProps(value, type, start, end, onChange)
        visible = true
    }

    override fun hide() {
        visible = false
    }
}

private data class DatePickerProps(
    val value: LocalDate?,
    val type: DateType,
    val start: LocalDate,
    val end: LocalDate,
    val onChange: (LocalDate) -> Unit,
)
