// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.informationbar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.theme.FontLinkColor
import com.miniocean404.sdk.components.weui.theme.FontSecondaryColorLight
import com.miniocean404.sdk.components.weui.theme.PrimaryColor
import com.miniocean404.sdk.components.weui.utils.clickableWithoutRipple

public enum class InformationBarType(
    public val backgroundColor: Color,
    public val iconColor: Color = Color.White,
    public val textColor: Color = Color.White,
    public val linkColor: Color = Color.White,
    public val closeIconColor: Color = Color.White,
) {
    WARN_STRONG(backgroundColor = Color(0xFFFA5151)),
    INFO(backgroundColor = Color(0f, 0f, 0f, 0.3f)),
    TIPS_STRONG(backgroundColor = Color(0xFFFA9D3B)),
    TIPS_WEAK(
        backgroundColor = Color.White,
        iconColor = FontSecondaryColorLight,
        textColor = FontSecondaryColorLight,
        linkColor = FontLinkColor,
        closeIconColor = FontSecondaryColorLight,
    ),
    SUCCESS(backgroundColor = PrimaryColor),
}

/**
 * 信息提示条。
 *
 * @param visible 是否显示
 * @param content 提示文字
 * @param type 提示类型
 * @param linkText 右侧链接文字
 * @param onLink 链接点击
 * @param onClose 关闭事件
 */
@Composable
public fun WeInformationBar(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    content: String,
    type: InformationBarType = InformationBarType.SUCCESS,
    linkText: String? = null,
    onLink: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(),
        exit = shrinkVertically(),
    ) {
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(type.backgroundColor)
                    .padding(16.dp, 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector =
                    if (type == InformationBarType.SUCCESS) {
                        Icons.Outlined.Check
                    } else {
                        Icons.Outlined.Info
                    },
                contentDescription = null,
                tint = type.iconColor,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = content, fontSize = 14.sp, color = type.textColor)
            Spacer(modifier = Modifier.weight(1f))
            linkText?.let {
                Text(
                    text = it,
                    fontSize = 14.sp,
                    color = type.linkColor,
                    modifier =
                        Modifier.clickableWithoutRipple {
                            onLink?.invoke()
                        },
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            onClose?.let {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    tint = type.closeIconColor,
                    modifier =
                        Modifier.clickableWithoutRipple {
                            it()
                        },
                )
            }
        }
    }
}
