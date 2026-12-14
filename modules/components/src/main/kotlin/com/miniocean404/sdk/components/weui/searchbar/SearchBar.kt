// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.searchbar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.theme.FontLinkColor
import com.miniocean404.sdk.components.weui.utils.clickableWithoutRipple

/**
 * WeUI 搜索栏。
 *
 * @param value 当前关键词
 * @param placeholder 占位文案
 * @param disabled 是否禁用
 * @param focused 受控聚焦状态；为 `null` 时由组件自身维护
 * @param onFocusChange 聚焦状态变化
 * @param onClick 点击搜索框
 * @param onChange 关键词变化
 */
@Composable
public fun WeSearchBar(
    value: String,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索",
    disabled: Boolean = false,
    focused: Boolean? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    onChange: (value: String) -> Unit,
) {
    var localFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val finalFocused = focused ?: localFocused

    fun setFocus(next: Boolean) {
        localFocused = next
        onFocusChange?.invoke(next)
    }

    LaunchedEffect(finalFocused) {
        if (finalFocused) {
            focusRequester.requestFocus()
        }
    }
    BackHandler(finalFocused) {
        setFocus(false)
    }

    Row(
        modifier = modifier.height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(10.dp)
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.onBackground)
                    .border(0.5.dp, MaterialTheme.colorScheme.outline, shape),
        ) {
            if (finalFocused) {
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    modifier = Modifier.focusRequester(focusRequester),
                    textStyle =
                        TextStyle(
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                modifier =
                                    Modifier
                                        .padding(start = 8.dp, end = 4.dp)
                                        .size(20.dp),
                                tint = MaterialTheme.colorScheme.onSecondary,
                            )
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (value.isEmpty()) {
                                    Text(
                                        text = placeholder,
                                        color = MaterialTheme.colorScheme.onSecondary,
                                        fontSize = 16.sp,
                                    )
                                }
                                innerTextField()
                            }
                        }
                    },
                )
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .clickableWithoutRipple {
                                if (!disabled) {
                                    setFocus(true)
                                }
                                onClick?.invoke()
                            },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        modifier =
                            Modifier
                                .padding(end = 4.dp)
                                .size(20.dp),
                        tint = MaterialTheme.colorScheme.onSecondary,
                    )
                    Text(
                        text = placeholder,
                        color = MaterialTheme.colorScheme.onSecondary,
                        fontSize = 16.sp,
                    )
                }
            }
        }
        if (finalFocused) {
            Text(
                text = "取消",
                color = FontLinkColor,
                fontSize = 16.sp,
                modifier =
                    Modifier
                        .clickableWithoutRipple {
                            setFocus(false)
                            onClear?.invoke()
                            onChange("")
                        }.padding(start = 8.dp),
            )
        }
    }
}
