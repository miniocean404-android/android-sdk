package com.miniocean404.sdk.components.tool

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.R
import com.miniocean404.sdk.components.mini.MiniIcon
import com.miniocean404.sdk.components.mini.MiniIconView
import com.miniocean404.sdk.components.mini.MiniSpacing
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.mini.ProvideMiniAccent
import com.miniocean404.sdk.components.weui.button.WeButtonVariant
import com.miniocean404.sdk.components.weui.ext.weStatusBarPadding

public val LocalToolBack: ProvidableCompositionLocal<(() -> Unit)?> = staticCompositionLocalOf<(() -> Unit)?> { null }

@Immutable
public data class ToolColors(
    val page: Color,
    val surface: Color,
    val ink: Color,
    val secondary: Color,
    val outline: Color,
)

private val lightToolColors =
    ToolColors(
        page = Color(0xFFF9F9F9),
        surface = Color.White,
        ink = Color(0xFF101010),
        secondary = Color(0xFF686868),
        outline = Color(0xFFE5E5E5),
    )

private val darkToolColors =
    ToolColors(
        page = Color.Black,
        surface = Color(0xFF212121),
        ink = Color(0xFFF9F9F9),
        secondary = Color(0xFFADADAD),
        outline = Color(0xFF393939),
    )

@Composable
public fun toolColors(): ToolColors = if (MiniTheme.isDark) darkToolColors else lightToolColors

@Composable
public fun ToolPage(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = toolColors()
    ProvideMiniAccent(colors.ink, colors.page) {
        Column(
            modifier
                .fillMaxSize()
                .background(colors.page)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            content = content,
        )
    }
}

@Composable
public fun ToolTopBar(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
) {
    val rootBack = LocalToolBack.current
    val backLabel = if (LocalConfiguration.current.locales[0].language == "zh") "返回" else "Back"
    Box(
        Modifier
            .fillMaxWidth()
            .weStatusBarPadding()
            .padding(start = 12.dp, top = MiniSpacing.topBarActionInset, end = 12.dp, bottom = 10.dp)
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 104.dp).semantics { heading() },
            color = toolColors().ink,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (onBack != null) {
            Row(Modifier.align(Alignment.TopStart)) {
                val colors = toolColors()
                FloatingCircleAction(
                    Modifier,
                    if (onBack === rootBack) "tool_root_back" else "tool_detail_back",
                    backLabel,
                    colors.surface,
                    colors.outline,
                    onBack,
                ) {
                    Icon(painterResource(R.drawable.sdk_components_mini_arrow_back), null, Modifier.size(26.dp), tint = colors.ink)
                }
            }
        }
        Row(
            Modifier.align(Alignment.TopEnd),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = actions,
        )
    }
}

@Composable
public fun ToolAction(
    icon: MiniIcon,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    val colors = toolColors()
    FloatingCircleAction(Modifier, tag, label, colors.surface, colors.outline, onClick) {
        MiniIconView(icon, contentDescription = null, tint = colors.ink, size = 24.dp)
    }
}

@Composable
public fun ToolButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    variant: WeButtonVariant,
    leadingIcon: MiniIcon?,
) {
    val colors = toolColors()
    val (background, ink) =
        when {
            !enabled -> {
                colors.page to colors.secondary
            }

            variant == WeButtonVariant.Primary -> {
                colors.ink to colors.page
            }

            variant == WeButtonVariant.Destructive -> {
                val destructive = MiniTheme.colors.destructive
                destructive.copy(alpha = 0.12f) to destructive
            }

            variant == WeButtonVariant.Ghost || variant == WeButtonVariant.Outline -> {
                Color.Transparent to colors.ink
            }

            else -> {
                colors.page to colors.ink
            }
        }
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(background)
            .then(if (variant == WeButtonVariant.Outline) Modifier.border(1.dp, colors.outline, CircleShape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) MiniIconView(leadingIcon, contentDescription = null, tint = ink, size = 16.dp)
        Text(
            text,
            color = ink,
            style = MiniTheme.typography.label,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
public fun ToolCard(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    ToolGroup(modifier, onClick) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
public fun ToolGroup(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = toolColors()
    val shape = RoundedCornerShape(26.dp)
    val interaction = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outline, shape)
            .then(interaction),
        content = content,
    )
}

@Composable
public fun ToolListRow(
    title: String,
    icon: MiniIcon?,
    modifier: Modifier,
    enabled: Boolean,
    onClick: (() -> Unit)?,
    trailing: @Composable RowScope.() -> Unit,
) {
    val colors = toolColors()
    val action = if (onClick == null) Modifier else Modifier.clickable(enabled, role = Role.Button, onClick = onClick)
    Row(
        modifier
            .fillMaxWidth()
            .then(action)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (enabled) colors.ink else colors.secondary
        if (icon != null) MiniIconView(icon, null, tint = ink, size = 21.dp)
        Text(title, Modifier.weight(1f), color = ink, style = MiniTheme.typography.body)
        trailing()
    }
}
