// Mini Tool extension on top of WeUI components (not from WeUI upstream).
package com.miniocean404.sdk.components.weui.ext

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.mini.MiniIcon
import com.miniocean404.sdk.components.mini.MiniIconView
import com.miniocean404.sdk.components.mini.MiniRadius
import com.miniocean404.sdk.components.mini.MiniSpacing
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.weui.button.ButtonSize
import com.miniocean404.sdk.components.weui.button.ButtonType
import com.miniocean404.sdk.components.weui.button.WeButton

/**
 * 状态标签色调。
 */
@Immutable
public enum class WeTagTone {
    Neutral,
    Primary,
    Success,
    Warning,
    Destructive,
}

/**
 * 状态标签。WeUI 的 [com.miniocean404.sdk.components.weui.badge.WeBadge]
 * 仅用于叠在内容上的角标，这里提供带文字的胶囊标签。
 *
 * @param text 标签文字
 * @param tone 语义色调
 */
@Composable
public fun WeTag(
    text: String,
    modifier: Modifier = Modifier,
    tone: WeTagTone = WeTagTone.Neutral,
) {
    val colors = MiniTheme.colors
    val (background, foreground) =
        when (tone) {
            WeTagTone.Neutral -> colors.secondary to colors.secondaryForeground
            WeTagTone.Primary -> colors.primary.copy(alpha = 0.14f) to colors.primary
            WeTagTone.Success -> colors.success.copy(alpha = 0.14f) to colors.success
            WeTagTone.Warning -> colors.warning.copy(alpha = 0.14f) to colors.warning
            WeTagTone.Destructive -> colors.destructive.copy(alpha = 0.14f) to colors.destructive
        }
    Box(
        modifier
            .clip(RoundedCornerShape(MiniRadius.sm))
            .background(background)
            .padding(horizontal = MiniSpacing.sm, vertical = MiniSpacing.xxs),
    ) {
        WeText(
            text = text,
            style = MiniTheme.typography.caption,
            color = foreground,
            maxLines = 1,
        )
    }
}

/**
 * 空状态。
 *
 * @param title 主文案
 * @param description 补充说明
 * @param icon 居中图标
 * @param actionLabel 操作按钮文字；与 [onAction] 同时提供才显示
 */
@Composable
public fun WeEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: MiniIcon = MiniIcon.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = MiniSpacing.xl, vertical = MiniSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MiniSpacing.md),
    ) {
        Box(
            Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(MiniRadius.lg))
                .background(MiniTheme.colors.primary.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center,
        ) {
            MiniIconView(
                icon = icon,
                contentDescription = null,
                size = 27.dp,
                tint = MiniTheme.colors.primary,
            )
        }
        WeText(
            title,
            style = MiniTheme.typography.heading,
            color = MiniTheme.colors.foreground,
            textAlign = TextAlign.Center,
        )
        if (description != null) {
            WeText(
                text = description,
                style = MiniTheme.typography.caption,
                color = MiniTheme.colors.mutedForeground,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            com.miniocean404.sdk.components.weui.button.WeActionButton(
                text = actionLabel,
                onClick = onAction,
                variant = com.miniocean404.sdk.components.weui.button.WeButtonVariant.Outline,
            )
        }
    }
}

/**
 * 错误状态。
 *
 * @param title 错误标题
 * @param message 错误详情
 * @param actionLabel 重试按钮文字
 * @param onAction 重试回调
 */
@Composable
public fun WeErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(MiniRadius.lg)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MiniTheme.colors.destructive.copy(alpha = 0.08f))
                .border(1.dp, MiniTheme.colors.destructive.copy(alpha = 0.3f), shape)
                .padding(MiniSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(MiniSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniIconView(
                icon = MiniIcon.Warning,
                contentDescription = null,
                tint = MiniTheme.colors.destructive,
                size = 18.dp,
            )
            Spacer(Modifier.width(MiniSpacing.sm))
            WeText(title, style = MiniTheme.typography.label, color = MiniTheme.colors.destructive)
        }
        WeText(message, style = MiniTheme.typography.body, color = MiniTheme.colors.foreground)
        if (actionLabel != null && onAction != null) {
            WeButton(
                text = actionLabel,
                type = ButtonType.PLAIN,
                size = ButtonSize.SMALL,
                onClick = onAction,
            )
        }
    }
}

/**
 * 危险操作提示条。
 *
 * @param text 提示内容
 */
@Composable
public fun WeRiskNotice(
    text: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(MiniRadius.md)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MiniTheme.colors.warning.copy(alpha = 0.1f))
                .border(1.dp, MiniTheme.colors.warning.copy(alpha = 0.25f), shape)
                .padding(MiniSpacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        MiniIconView(
            icon = MiniIcon.Warning,
            contentDescription = null,
            tint = MiniTheme.colors.warning,
            size = 18.dp,
        )
        Spacer(Modifier.width(MiniSpacing.sm))
        WeText(text, style = MiniTheme.typography.caption, color = MiniTheme.colors.foreground)
    }
}

/**
 * 加载指示器，带可选的说明文字。
 *
 * @param label 加载说明
 */
@Composable
public fun WeLoadingState(
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    Column(
        modifier = modifier.padding(MiniSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MiniSpacing.sm),
    ) {
        com.miniocean404.sdk.components.weui.loading.WeLoading(
            size = 24.dp,
            color = MiniTheme.colors.primary,
        )
        if (label != null) {
            WeText(
                text = label,
                style = MiniTheme.typography.caption,
                color = MiniTheme.colors.mutedForeground,
            )
        }
    }
}

/**
 * 文本。集中默认行高与字重，避免每个页面重复设置。
 */
@Composable
public fun WeText(
    text: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MiniTheme.typography.body,
    color: Color = MiniTheme.colors.foreground,
    textAlign: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    androidx.compose.material3.Text(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, textAlign = textAlign),
        maxLines = maxLines,
        overflow = overflow,
    )
}
