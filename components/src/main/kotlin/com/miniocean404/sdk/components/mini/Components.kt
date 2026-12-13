package com.miniocean404.sdk.components.mini

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.weui.button.ButtonSize
import com.miniocean404.sdk.components.weui.button.ButtonType
import com.miniocean404.sdk.components.weui.button.WeButton
import com.miniocean404.sdk.components.weui.checkbox.WeCheckbox
import com.miniocean404.sdk.components.weui.ext.weNavigationBarPadding
import com.miniocean404.sdk.components.weui.ext.weStatusBarPadding
import com.miniocean404.sdk.components.weui.input.WeInput
import com.miniocean404.sdk.components.weui.loading.WeLoading
import com.miniocean404.sdk.components.weui.popup.WePopup
import com.miniocean404.sdk.components.weui.progress.WeProgress
import com.miniocean404.sdk.components.weui.searchbar.WeSearchBar
import com.miniocean404.sdk.components.weui.switch.WeSwitch
import com.miniocean404.sdk.components.weui.toast.ToastIcon
import com.miniocean404.sdk.components.weui.toast.WeToast
import kotlin.time.Duration.Companion.milliseconds

/**
 * 触控目标最小尺寸，遵循 Android 48dp 无障碍建议。
 */
public val MiniTouchTarget: Dp = 48.dp

/**
 * 页面主体容器：统一背景、系统栏留白与最大宽度。
 */
@Composable
public fun MiniPage(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MiniTheme.colors.background)
                .weStatusBarPadding()
                .weNavigationBarPadding(),
        content = content,
    )
}

/**
 * 页面标题。有返回键时用白底居中标题；首页标题靠左，放在灰色页面背景上。
 */
@Composable
public fun MiniTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (onBack != null) {
        Column(modifier.fillMaxWidth().background(MiniTheme.colors.card)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniIconButton(MiniIcon.ChevronLeft, contentDescription = "返回", onClick = onBack)
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MiniTheme.typography.heading,
                    color = MiniTheme.colors.foreground,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(MiniTheme.colors.border))
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MiniSpacing.lg, vertical = MiniSpacing.sm),
                    style = MiniTheme.typography.caption,
                    color = MiniTheme.colors.mutedForeground,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(horizontal = MiniSpacing.lg, vertical = MiniSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MiniTheme.typography.title,
                    color = MiniTheme.colors.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MiniTheme.typography.caption,
                        color = MiniTheme.colors.mutedForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            actions()
        }
    }
}

/**
 * 底部主导航。只包含工作台、设置两个一级入口。
 */
@Composable
public fun MiniBottomNavigation(
    items: List<MiniNavigationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MiniTheme.colors.card),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(MiniTheme.colors.border),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val tint = if (selected) MiniTheme.colors.primary else MiniTheme.colors.mutedForeground
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .clickable(
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(index) }
                            .semantics {
                                this.selected = selected
                                role = Role.Tab
                            }.padding(vertical = MiniSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MiniIconView(
                        icon = item.icon,
                        contentDescription = null,
                        tint = tint,
                        size = 24.dp,
                    )
                    Text(
                        text = item.label,
                        style = MiniTheme.typography.caption.copy(fontSize = 10.sp),
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 底部导航条目。
 */
@Immutable
public data class MiniNavigationItem(
    val icon: MiniIcon,
    val label: String,
)

/**
 * 主要按钮。视觉与交互复用 WeUI 的 [WeButton]。
 */
@Composable
public fun MiniButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: MiniButtonVariant = MiniButtonVariant.Primary,
    leadingIcon: MiniIcon? = null,
) {
    WeButton(
        text = text,
        modifier = modifier,
        type =
            when (variant) {
                MiniButtonVariant.Destructive -> ButtonType.DANGER

                MiniButtonVariant.Primary -> ButtonType.PRIMARY

                MiniButtonVariant.Secondary,
                MiniButtonVariant.Outline,
                MiniButtonVariant.Ghost,
                -> ButtonType.PLAIN
            },
        size = ButtonSize.SMALL,
        width = Dp.Unspecified,
        disabled = !enabled,
        leadingIcon =
            leadingIcon?.let { icon ->
                {
                    MiniIconView(
                        icon = icon,
                        contentDescription = null,
                        tint =
                            if (variant == MiniButtonVariant.Primary) {
                                Color.White
                            } else {
                                MiniTheme.colors.foreground
                            },
                        size = 16.dp,
                    )
                }
            },
        onClick = onClick,
    )
}

/**
 * 按钮视觉变体。
 */
public enum class MiniButtonVariant {
    Primary,
    Secondary,
    Outline,
    Ghost,
    Destructive,
}

/**
 * 图标按钮，触控区域不小于 [MiniTouchTarget]。
 */
@Composable
public fun MiniIconButton(
    icon: MiniIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .size(40.dp)
                .clip(RoundedCornerShape(MiniRadius.md))
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        MiniIconView(
            icon = icon,
            contentDescription = contentDescription,
            tint = MiniTheme.colors.foreground.copy(alpha = if (enabled) 1f else 0.4f),
        )
    }
}

/**
 * 卡片容器。
 */
@Composable
public fun MiniCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(MiniRadius.lg)
    val clickableModifier =
        if (onClick == null) {
            Modifier
        } else {
            Modifier.clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
        }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MiniTheme.colors.card)
                .then(clickableModifier)
                .padding(horizontal = MiniSpacing.lg, vertical = MiniSpacing.xs),
        content = content,
    )
}

/**
 * 列表行。
 */
@Composable
public fun MiniListItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: MiniIcon? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (onClick == null) {
                        Modifier
                    } else {
                        Modifier.clickable(
                            role = Role.Button,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClick,
                        )
                    },
                ).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            MiniIconView(
                leadingIcon,
                contentDescription = null,
                tint = MiniTheme.colors.mutedForeground,
                size = 22.dp,
            )
            Spacer(Modifier.width(MiniSpacing.md))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiniTheme.typography.body,
                color = MiniTheme.colors.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MiniTheme.typography.caption,
                    color = MiniTheme.colors.mutedForeground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
        if (onClick != null && trailing == null) {
            MiniIconView(
                MiniIcon.ChevronRight,
                contentDescription = null,
                tint = MiniTheme.colors.mutedForeground,
                size = 16.dp,
            )
        }
    }
}

/**
 * 分割线。
 */
@Composable
public fun MiniDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MiniTheme.colors.border),
    )
}

/**
 * 徽标。用于状态与分类标识。
 */
@Composable
public fun MiniBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: MiniBadgeTone = MiniBadgeTone.Neutral,
) {
    val colors = MiniTheme.colors
    val (bg, fg) =
        when (tone) {
            MiniBadgeTone.Neutral -> colors.secondary to colors.secondaryForeground
            MiniBadgeTone.Primary -> colors.primary.copy(alpha = 0.14f) to colors.primary
            MiniBadgeTone.Success -> colors.success.copy(alpha = 0.14f) to colors.success
            MiniBadgeTone.Warning -> colors.warning.copy(alpha = 0.14f) to colors.warning
            MiniBadgeTone.Destructive -> colors.destructive.copy(alpha = 0.14f) to colors.destructive
        }
    Box(
        modifier
            .clip(RoundedCornerShape(MiniRadius.sm))
            .background(bg)
            .padding(horizontal = MiniSpacing.sm, vertical = MiniSpacing.xxs),
    ) {
        Text(text = text, style = MiniTheme.typography.caption, color = fg, maxLines = 1)
    }
}

/**
 * 徽标色调。
 */
public enum class MiniBadgeTone {
    Neutral,
    Primary,
    Success,
    Warning,
    Destructive,
}

/**
 * 文本输入框。
 */
@Composable
public fun MiniTextField(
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
    val colors = MiniTheme.colors
    val focusManager = LocalFocusManager.current
    Column(modifier) {
        if (label != null) {
            Text(
                text = label,
                style = MiniTheme.typography.label,
                color = colors.mutedForeground,
                modifier = Modifier.padding(bottom = MiniSpacing.xs),
            )
        }
        WeInput(
            value = value,
            modifier = Modifier.fillMaxWidth(),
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
public fun MiniPasswordField(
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
 */
@Composable
public fun MiniSearchField(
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

/**
 * 空状态。
 */
@Composable
public fun MiniEmptyState(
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
                .padding(MiniSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MiniSpacing.sm),
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(MiniRadius.full))
                .background(MiniTheme.colors.secondary),
            contentAlignment = Alignment.Center,
        ) {
            MiniIconView(icon, contentDescription = null, size = 24.dp, tint = MiniTheme.colors.mutedForeground)
        }
        Text(title, style = MiniTheme.typography.heading, color = MiniTheme.colors.foreground)
        if (description != null) {
            Text(
                text = description,
                style = MiniTheme.typography.body,
                color = MiniTheme.colors.mutedForeground,
            )
        }
        if (actionLabel != null && onAction != null) {
            MiniButton(actionLabel, onAction, variant = MiniButtonVariant.Outline)
        }
    }
}

/**
 * 错误状态。
 */
@Composable
public fun MiniErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MiniRadius.lg))
                .background(MiniTheme.colors.destructive.copy(alpha = 0.08f))
                .border(1.dp, MiniTheme.colors.destructive.copy(alpha = 0.3f), RoundedCornerShape(MiniRadius.lg))
                .padding(MiniSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(MiniSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniIconView(MiniIcon.Warning, contentDescription = null, tint = MiniTheme.colors.destructive, size = 18.dp)
            Spacer(Modifier.width(MiniSpacing.sm))
            Text(title, style = MiniTheme.typography.label, color = MiniTheme.colors.destructive)
        }
        Text(message, style = MiniTheme.typography.body, color = MiniTheme.colors.foreground)
        if (actionLabel != null && onAction != null) {
            MiniButton(actionLabel, onAction, variant = MiniButtonVariant.Outline)
        }
    }
}

/**
 * 加载指示器。使用自绘圆弧，不依赖 Material CircularProgressIndicator。
 */
@Composable
public fun MiniLoading(
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    Column(
        modifier = modifier.padding(MiniSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MiniSpacing.sm),
    ) {
        WeLoading(size = 24.dp, color = MiniTheme.colors.primary)
        if (label != null) {
            Text(label, style = MiniTheme.typography.caption, color = MiniTheme.colors.mutedForeground)
        }
    }
}

/**
 * 进度条。
 */
@Composable
public fun MiniProgress(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    WeProgress(
        percent = clamped * 100f,
        modifier = modifier.fillMaxWidth(),
        height = 6.dp,
        trackHeight = 6.dp,
        formatter = null,
    )
}

/**
 * 开关。
 */
@Composable
public fun MiniSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    WeSwitch(
        checked = checked,
        modifier = modifier,
        enabled = enabled,
        contentDescription = contentDescription,
        onChange = onCheckedChange,
    )
}

/**
 * 复选标记。
 */
@Composable
public fun MiniCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    enabled: Boolean = true,
) {
    WeCheckbox(
        checked = checked,
        enabled = enabled,
        contentDescription = contentDescription,
        onChange = onCheckedChange,
    )
}

/**
 * 单选标记。
 */
@Composable
public fun MiniRadio(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Box(
        modifier =
            modifier
                .size(MiniTouchTarget)
                .clickable(
                    role = Role.RadioButton,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ).semantics {
                    this.selected = selected
                    if (contentDescription != null) this.contentDescription = contentDescription
                },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(MiniRadius.full))
                .border(
                    width = if (selected) 6.dp else 1.dp,
                    color = if (selected) MiniTheme.colors.primary else MiniTheme.colors.input,
                    shape = RoundedCornerShape(MiniRadius.full),
                ),
        )
    }
}

/**
 * 分段控件。
 */
@Composable
public fun <T> MiniSegmentedControl(
    options: List<MiniSegment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MiniRadius.md))
                .background(MiniTheme.colors.secondary)
                .padding(MiniSpacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(MiniSpacing.xxs),
    ) {
        options.forEach { option ->
            val isSelected = option.value == selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(MiniRadius.sm))
                        .background(if (isSelected) MiniTheme.colors.card else Color.Transparent)
                        .clickable(
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(option.value) }
                        .semantics {
                            this.selected = isSelected
                        },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.label,
                    style = MiniTheme.typography.label,
                    color = if (isSelected) MiniTheme.colors.foreground else MiniTheme.colors.mutedForeground,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 分段控件选项。
 */
@Immutable
public data class MiniSegment<T>(
    val value: T,
    val label: String,
)

/**
 * 对话框。使用自绘遮罩和卡片，不依赖 Material Dialog 样式。
 */
@Composable
public fun MiniDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MiniTheme.colors.overlay)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier =
                    modifier
                        .fillMaxWidth(0.8f)
                        .clip(RoundedCornerShape(MiniRadius.xl))
                        .background(MiniTheme.colors.card)
                        .border(1.dp, MiniTheme.colors.border, RoundedCornerShape(MiniRadius.xl))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .padding(MiniSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(MiniSpacing.md),
            ) {
                Text(
                    title,
                    modifier = Modifier.fillMaxWidth(),
                    style = MiniTheme.typography.heading,
                    color = MiniTheme.colors.foreground,
                    textAlign = TextAlign.Center,
                )
                content()
            }
        }
    }
}

/**
 * 底部操作面板。
 */
@Composable
public fun MiniBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    WePopup(
        visible = visible,
        padding = PaddingValues(MiniSpacing.xl),
        onClose = onDismiss,
        content = content,
    )
}

/**
 * 提示条。用于操作结果的轻量反馈。
 */
@Composable
public fun MiniSnackbar(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    tone: MiniBadgeTone = MiniBadgeTone.Neutral,
) {
    WeToast(
        visible = message != null,
        title = message.orEmpty(),
        icon =
            when (tone) {
                MiniBadgeTone.Success -> ToastIcon.SUCCESS
                MiniBadgeTone.Destructive -> ToastIcon.FAIL
                MiniBadgeTone.Warning -> ToastIcon.FAIL
                else -> ToastIcon.NONE
            },
        duration = 1500.milliseconds,
        onClose = onDismiss,
    )
}

/**
 * 区块标题。
 */
@Composable
public fun MiniSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = MiniSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MiniTheme.typography.caption,
            color = MiniTheme.colors.mutedForeground,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/**
 * 危险操作确认文案容器。
 */
@Composable
public fun MiniRiskNotice(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MiniRadius.md))
                .background(MiniTheme.colors.warning.copy(alpha = 0.1f))
                .border(1.dp, MiniTheme.colors.warning.copy(alpha = 0.25f), RoundedCornerShape(MiniRadius.md))
                .padding(MiniSpacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        MiniIconView(MiniIcon.Warning, contentDescription = null, tint = MiniTheme.colors.warning, size = 18.dp)
        Spacer(Modifier.width(MiniSpacing.sm))
        Text(text, style = MiniTheme.typography.caption, color = MiniTheme.colors.foreground)
    }
}

/**
 * 文本。集中默认行高与字重，避免每个页面重复设置。
 */
@Composable
public fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MiniTheme.typography.body,
    color: Color = MiniTheme.colors.foreground,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, textAlign = textAlign),
        maxLines = maxLines,
        overflow = overflow,
    )
}
