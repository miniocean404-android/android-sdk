// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.button

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.loading.WeLoading
import com.miniocean404.sdk.components.weui.theme.DangerColorLight
import com.miniocean404.sdk.components.weui.theme.FontColorDark
import com.miniocean404.sdk.components.weui.theme.FontColorLight
import com.miniocean404.sdk.components.weui.theme.PrimaryColor

public enum class ButtonType {
    PRIMARY,
    DANGER,
    PLAIN,
}

/**
 * 页面常用按钮变体。映射到 WeUI 的 PRIMARY / DANGER / PLAIN 三种类型。
 */
public enum class WeButtonVariant {
    Primary,
    Secondary,
    Outline,
    Ghost,
    Destructive,
}

public enum class ButtonSize(
    public val padding: PaddingValues,
    public val fontSize: TextUnit,
    public val borderRadius: Dp = 8.dp,
) {
    LARGE(PaddingValues(vertical = 12.dp, horizontal = 24.dp), 17.sp),
    MEDIUM(PaddingValues(vertical = 10.dp, horizontal = 24.dp), 14.sp),
    SMALL(PaddingValues(vertical = 6.dp, horizontal = 12.dp), 14.sp, 6.dp),
}

/**
 * 按钮。
 *
 * @param text 按钮文字
 * @param type 类型
 * @param size 大小
 * @param width 宽度
 * @param disabled 是否禁用
 * @param loading 是否加载中
 * @param onClick 点击事件
 */
@Composable
public fun WeButton(
    text: String,
    modifier: Modifier = Modifier,
    type: ButtonType = ButtonType.PRIMARY,
    size: ButtonSize = ButtonSize.LARGE,
    width: Dp = 184.dp,
    disabled: Boolean = false,
    loading: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = buttonColorSchemeOf(type)
    val localDisabled = disabled || loading

    Box(
        Modifier
            .then(
                if (size != ButtonSize.SMALL && width.isSpecified) {
                    Modifier.width(width)
                } else {
                    Modifier
                },
            ).clip(RoundedCornerShape(size.borderRadius))
            .clickable(enabled = !localDisabled) {
                onClick?.invoke()
            }.background(colors.containerColor)
            .padding(size.padding)
            .alpha(if (disabled) 0.7f else 1f)
            .then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                WeLoading(color = colors.contentColor)
                Spacer(Modifier.width(8.dp))
            }
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(Modifier.width(6.dp))
            }

            Text(
                text,
                color = colors.contentColor,
                fontSize = size.fontSize,
            )
        }
    }
}

/**
 * 自适应宽度按钮，供页面按语义变体调用。
 *
 * @param text 按钮文字
 * @param onClick 点击事件
 * @param enabled 是否可用
 * @param variant 语义变体
 * @param leadingIcon 行首图标
 */
@Composable
public fun WeActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: WeButtonVariant = WeButtonVariant.Primary,
    leadingIcon: com.miniocean404.sdk.components.mini.MiniIcon? = null,
) {
    WeButton(
        text = text,
        modifier = modifier,
        type =
            when (variant) {
                WeButtonVariant.Primary -> ButtonType.PRIMARY

                WeButtonVariant.Destructive -> ButtonType.DANGER

                WeButtonVariant.Secondary,
                WeButtonVariant.Outline,
                WeButtonVariant.Ghost,
                -> ButtonType.PLAIN
            },
        size = ButtonSize.SMALL,
        width = Dp.Unspecified,
        disabled = !enabled,
        leadingIcon =
            leadingIcon?.let { icon ->
                {
                    com.miniocean404.sdk.components.mini.MiniIconView(
                        icon = icon,
                        contentDescription = null,
                        tint =
                            if (variant == WeButtonVariant.Primary) {
                                Color.White
                            } else {
                                androidx.compose.material3.MaterialTheme.colorScheme.onPrimary
                            },
                        size = 16.dp,
                    )
                }
            },
        onClick = onClick,
    )
}

private data class ButtonColors(
    val containerColor: Color,
    val contentColor: Color,
)

@Composable
private fun buttonColorSchemeOf(type: ButtonType): ButtonColors =
    when (type) {
        ButtonType.PRIMARY -> {
            ButtonColors(PrimaryColor, Color.White)
        }

        ButtonType.DANGER -> {
            if (isSystemInDarkTheme()) {
                ButtonColors(DangerColorLight, FontColorDark)
            } else {
                ButtonColors(Color.Black.copy(0.05f), DangerColorLight)
            }
        }

        ButtonType.PLAIN -> {
            if (isSystemInDarkTheme()) {
                ButtonColors(Color.White.copy(0.1f), FontColorDark)
            } else {
                ButtonColors(Color.Black.copy(0.05f), FontColorLight)
            }
        }
    }
