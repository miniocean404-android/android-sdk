package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.mini.MiniIcon
import com.miniocean404.sdk.components.mini.MiniIconView
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.tool.FloatingCircleAction

private fun panelColors(dark: Boolean) =
    (if (dark) darkColorScheme() else lightColorScheme()).let { base ->
        val page = if (dark) Color.Black else Color(0xFFF9F9F9)
        val ink = if (dark) Color.White else Color(0xFF101010)
        val secondary = if (dark) Color(0xFFB8B8B8) else Color(0xFF686868)
        val selected = if (dark) Color(0xFF1F1F1F) else Color(0xFFECECEC)
        val line = if (dark) Color(0xFF4A4A4A) else Color(0xFFE4E4E4)
        val action = if (dark) Color(0xFF66CCFF) else Color(0xFF0078B4)
        base.copy(
            background = page,
            onBackground = ink,
            surface = page,
            onSurface = ink,
            surfaceContainer = if (dark) Color(0xFF212121) else Color.White,
            surfaceContainerHigh = if (dark) Color(0xFF303030) else Color.White,
            surfaceVariant = selected,
            onSurfaceVariant = secondary,
            primary = action,
            onPrimary = if (dark) Color.Black else Color.White,
            primaryContainer = selected,
            onPrimaryContainer = ink,
            secondary = secondary,
            onSecondary = page,
            secondaryContainer = if (dark) Color(0xFF163C52) else Color(0xFFE2F3FC),
            onSecondaryContainer = if (dark) Color(0xFF9CDAFF) else Color(0xFF005D8C),
            outline = if (dark) Color(0xFF777777) else Color(0xFFB9B9B9),
            outlineVariant = line,
            surfaceTint = Color.Transparent,
        )
    }

private val lightPanel = panelColors(false)
private val darkPanel = panelColors(true)
private val panelShapes =
    Shapes(
        extraSmall = RoundedCornerShape(14.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(22.dp),
    )

@Composable
internal fun DebugTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (MiniTheme.isDark) darkPanel else lightPanel,
        shapes = panelShapes,
        content = content,
    )
}

@Composable
internal fun Modifier.floatingSurface(
    shape: Shape,
    shadow: Shadow,
): Modifier =
    dropShadow(shape, shadow)
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, shape)

@Composable
internal fun DebugAction(
    tag: String,
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FloatingCircleAction(Modifier, tag, label, colors.surfaceContainerHigh, colors.outlineVariant, onClick, icon)
}

@Composable
internal fun DebugTopBar(
    title: String?,
    onBack: () -> Unit,
    onClose: () -> Unit,
    action: (@Composable () -> Unit)? = null,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 2.dp)) {
        DebugAction("debugkit.panel.back", "返回", onBack) {
            MiniIconView(MiniIcon.ChevronLeft, null, tint = ink, size = 23.dp)
        }
        if (title != null) {
            Text(
                title,
                Modifier.align(Alignment.Center).padding(horizontal = 54.dp).semantics { heading() },
                color = ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            action?.invoke()
            DebugAction("debugkit.close", "收起调试面板", onClose) {
                MiniIconView(MiniIcon.Close, null, tint = ink, size = 21.dp)
            }
        }
    }
}

@Composable
internal fun DebugSection(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title != null) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        content()
    }
}

@Composable
internal fun DebugSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(tag)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Switch(
            checked,
            onCheckedChange = null,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    uncheckedTrackColor = MaterialTheme.colorScheme.outlineVariant,
                    uncheckedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color.White,
                    checkedThumbColor = Color.White,
                ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebugSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChangeFinished: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val state = remember(valueRange) { SliderState(value = value, steps = 0, trackRange = valueRange) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        onValueChangeFinished = onValueChangeFinished,
        thumb = { Box(Modifier.size(24.dp).floatingSurface(CircleShape, MiniTheme.floatingShadows.control)) },
        track = {
            val fraction = (value - valueRange.start) / (valueRange.endInclusive - valueRange.start)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(colors.outlineVariant),
            ) {
                Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(5.dp).background(colors.primary))
            }
        },
    )
}

@Composable
internal fun DebugHint(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}
