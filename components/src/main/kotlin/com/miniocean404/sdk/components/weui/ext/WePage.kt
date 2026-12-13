// Mini Tool extension on top of WeUI components (not from WeUI upstream).
package com.miniocean404.sdk.components.weui.ext

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.mini.MiniFontFamily
import com.miniocean404.sdk.components.mini.MiniIcon
import com.miniocean404.sdk.components.mini.MiniIconView
import com.miniocean404.sdk.components.mini.MiniRadius
import com.miniocean404.sdk.components.mini.MiniSpacing
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.mini.MiniTouchTarget

/**
 * 页面容器：统一 WeUI 背景色。底部不做硬留白——页面内容（滚动列表/表单）可延伸到
 * 手势条（系统导航栏）下方；滚动容器末尾用 [WeBottomBarSpacer] 或 contentPadding
 * 保证末项滚动到底时仍完整可见。
 */
@Composable
public fun WePage(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MiniTheme.colors.background),
        content = content,
    )
}

/**
 * 页面标题栏。一级页面使用大标题；详情页使用紧凑的单行导航头。
 *
 * @param title 页面标题
 * @param subtitle 标题下方说明
 * @param eyebrow 标题上方的短标签，仅一级页面使用
 * @param onBack 返回回调；为 `null` 时按一级页面样式渲染
 * @param actions 右侧操作区
 */
@Composable
public fun WeTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    eyebrow: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (onBack != null) {
        Column(
            modifier
                .fillMaxWidth()
                .background(MiniTheme.colors.card)
                .weStatusBarPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .padding(horizontal = MiniSpacing.xs, vertical = MiniSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WeIconButton(MiniIcon.ChevronLeft, "返回", onBack)
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(horizontal = MiniSpacing.sm),
                ) {
                    WeText(
                        text = title,
                        style = MiniTheme.typography.heading,
                        color = MiniTheme.colors.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        WeText(
                            text = subtitle,
                            style = MiniTheme.typography.caption,
                            color = MiniTheme.colors.mutedForeground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MiniSpacing.xs),
                    content = actions,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MiniSpacing.lg)
                    .height(0.5.dp)
                    .background(MiniTheme.colors.border),
            )
        }
    } else {
        Column(
            modifier =
                modifier
                    .fillMaxWidth()
                    .weStatusBarPadding()
                    .padding(
                        start = MiniSpacing.xl - MiniSpacing.xs,
                        end = MiniSpacing.xl - MiniSpacing.xs,
                        top = MiniSpacing.lg,
                        bottom = MiniSpacing.md,
                    ),
        ) {
            if (eyebrow != null) {
                WeText(
                    text = eyebrow,
                    style =
                        MiniTheme.typography.caption.copy(
                            fontFamily = MiniFontFamily.mono,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.2.sp,
                        ),
                    color = MiniTheme.colors.primary,
                    maxLines = 1,
                    // 与标题左缘对齐（标题行让出了悬浮菜单按钮的槽位）
                    modifier = Modifier.padding(start = 44.dp),
                )
                Spacer(Modifier.height(MiniSpacing.sm))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 壳层把全局菜单按钮 absolute 悬浮在左上角，标题为其让出固定槽位
                Spacer(Modifier.width(44.dp))
                Column(Modifier.weight(1f)) {
                    WeText(
                        text = title,
                        style = MiniTheme.typography.display,
                        color = MiniTheme.colors.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        WeText(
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
}

/**
 * 底部主导航。只包含工作台、设置两个一级入口。
 */
@Composable
public fun WeBottomNavigation(
    items: List<WeNavigationItem>,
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
                val isSelected = index == selectedIndex
                val tint =
                    if (isSelected) {
                        MiniTheme.colors.primary
                    } else {
                        MiniTheme.colors.mutedForeground
                    }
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
                                this.selected = isSelected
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
                    WeText(
                        text = item.label,
                        style = MiniTheme.typography.caption.copy(fontSize = 10.sp),
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(weNavigationBarInsets()))
    }
}

/**
 * 底部导航条目。
 */
@Immutable
public data class WeNavigationItem(
    val icon: MiniIcon,
    val label: String,
)

/**
 * 图标按钮，触控区域不小于 [MiniTouchTarget]。
 */
@Composable
public fun WeIconButton(
    icon: MiniIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier =
            modifier
                .size(40.dp)
                .clip(RoundedCornerShape(MiniRadius.md))
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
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
 * 卡片容器。WeUI 风格白底圆角，可选点击。
 */
@Composable
public fun WeCard(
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
                .border(0.5.dp, MiniTheme.colors.border, shape)
                .then(clickableModifier)
                .padding(horizontal = MiniSpacing.lg, vertical = MiniSpacing.sm),
        content = content,
    )
}

/**
 * 列表行。
 *
 * @param title 主标题
 * @param subtitle 次要说明
 * @param leadingIcon 行首图标
 * @param trailing 行尾自定义内容；为 `null` 且可点击时显示右箭头
 * @param onClick 点击回调
 */
@Composable
public fun WeListItem(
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
                ).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(MiniRadius.md))
                        .background(MiniTheme.colors.secondary),
                contentAlignment = Alignment.Center,
            ) {
                MiniIconView(
                    leadingIcon,
                    contentDescription = null,
                    tint = MiniTheme.colors.foreground,
                    size = 21.dp,
                )
            }
            Spacer(Modifier.width(MiniSpacing.md))
        }
        Column(Modifier.weight(1f)) {
            WeText(
                text = title,
                style = MiniTheme.typography.body.copy(fontWeight = FontWeight.Medium),
                color = MiniTheme.colors.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                WeText(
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
 * 设置开关行。用于全局设置和工具内配置，保持统一的标题、说明与开关间距。
 *
 * @param title 设置项名称
 * @param checked 当前是否开启
 * @param onCheckedChange 状态变化回调
 * @param subtitle 补充说明
 * @param leadingIcon 可选的语义图标
 */
@Composable
public fun WeSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: MiniIcon? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(MiniRadius.sm))
                        .background(MiniTheme.colors.secondary),
                contentAlignment = Alignment.Center,
            ) {
                MiniIconView(
                    icon = leadingIcon,
                    contentDescription = null,
                    tint = MiniTheme.colors.foreground,
                    size = 19.dp,
                )
            }
            Spacer(Modifier.width(MiniSpacing.md))
        }
        Column(Modifier.weight(1f)) {
            WeText(
                text = title,
                style = MiniTheme.typography.body,
                color = MiniTheme.colors.foreground,
            )
            if (subtitle != null) {
                WeText(
                    text = subtitle,
                    style = MiniTheme.typography.caption,
                    color = MiniTheme.colors.mutedForeground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(MiniSpacing.md))
        com.miniocean404.sdk.components.weui.switch.WeSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescription = title,
        )
    }
}

/**
 * 区块标题。
 */
@Composable
public fun WeSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = MiniSpacing.xs, vertical = MiniSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WeText(
            text = text,
            style = MiniTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
            color = MiniTheme.colors.mutedForeground,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/**
 * 单选筛选标签。用于分类、筛选条件等紧凑选项。
 *
 * @param text 标签文字
 * @param selected 是否选中
 * @param onClick 点击回调
 */
@Composable
public fun WeChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(MiniRadius.full)
    val background = if (selected) MiniTheme.colors.primary else MiniTheme.colors.card
    val border = if (selected) MiniTheme.colors.primary else MiniTheme.colors.border
    Box(
        modifier =
            modifier
                .height(48.dp)
                .clickable(
                    role = Role.Tab,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ).semantics { this.selected = selected }
                .padding(vertical = MiniSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .height(32.dp)
                    .clip(shape)
                    .background(background)
                    .border(0.5.dp, border, shape)
                    .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeText(
                text = text,
                style = MiniTheme.typography.caption,
                color =
                    if (selected) {
                        MiniTheme.colors.primaryForeground
                    } else {
                        MiniTheme.colors.foreground
                    },
                maxLines = 1,
            )
        }
    }
}

/**
 * 功能入口磁贴。用于一级页和工具首页，把图标、标题与一句说明收进同一层级。
 *
 * @param title 功能名称
 * @param description 一句话说明
 * @param icon 语义图标
 * @param onClick 点击回调
 * @param emphasized 是否使用主色强调
 */
@Composable
public fun WeFeatureTile(
    title: String,
    description: String,
    icon: MiniIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    val shape = RoundedCornerShape(MiniRadius.lg)
    val iconBackground =
        if (emphasized) {
            MiniTheme.colors.primary
        } else {
            MiniTheme.colors.primary.copy(alpha = 0.12f)
        }
    val iconTint =
        if (emphasized) {
            MiniTheme.colors.primaryForeground
        } else {
            MiniTheme.colors.primary
        }
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(MiniTheme.colors.card)
                .border(0.5.dp, MiniTheme.colors.border, shape)
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ).padding(MiniSpacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(MiniRadius.md))
                        .background(iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                MiniIconView(
                    icon = icon,
                    contentDescription = null,
                    tint = iconTint,
                    size = 21.dp,
                )
            }
            Spacer(Modifier.weight(1f))
            MiniIconView(
                icon = MiniIcon.ChevronRight,
                contentDescription = null,
                tint = MiniTheme.colors.mutedForeground,
                size = 16.dp,
            )
        }
        Spacer(Modifier.height(MiniSpacing.md))
        WeText(
            text = title,
            style = MiniTheme.typography.heading,
            color = MiniTheme.colors.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(MiniSpacing.xxs))
        WeText(
            text = description,
            style = MiniTheme.typography.caption,
            color = MiniTheme.colors.mutedForeground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
