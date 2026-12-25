package com.miniocean404.sdk.debugkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.mini.MiniIcon
import com.miniocean404.sdk.components.mini.MiniIconView
import com.miniocean404.sdk.components.mini.MiniTheme

internal enum class CatalogMenu { Layout, Categories }

@Composable
internal fun LayoutAction(onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    DebugAction("catalog.layout", "切换布局", onClick) {
        Canvas(Modifier.size(24.dp)) {
            for (x in listOf(0.2f, 0.5f, 0.8f)) drawCircle(ink, 2.dp.toPx(), Offset(size.width * x, center.y))
        }
    }
}

@Composable
internal fun SearchBar(
    editing: Boolean,
    query: String,
    filtered: Boolean,
    onFilter: () -> Unit,
    onSearch: () -> Unit,
    onQuery: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = if (editing) 12.dp else 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).height(48.dp).floatingSurface(CircleShape, MiniTheme.floatingShadows.control),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    focus.clearFocus()
                    onFilter()
                }, modifier = Modifier.testTag("catalog.filter")) {
                    Box(
                        Modifier.size(32.dp).then(if (filtered) Modifier.background(colors.onSurface, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        MiniIconView(MiniIcon.Filter, "筛选分类", tint = if (filtered) colors.surface else colors.onSurface)
                    }
                }
                val target = Modifier.weight(1f).height(48.dp).testTag("catalog.search")
                if (editing) {
                    val request = remember { FocusRequester() }
                    BasicTextField(
                        query,
                        onQuery,
                        modifier = target.focusRequester(request).semantics { contentDescription = "搜索工具" },
                        textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
                        cursorBrush = SolidColor(colors.onSurface),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        decorationBox = { field ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) Text("搜索工具", color = colors.onSurfaceVariant, maxLines = 1)
                                field()
                            }
                        },
                    )
                    LaunchedEffect(Unit) { request.requestFocus() }
                    if (query.isNotEmpty()) {
                        IconButton({ onQuery("") }, Modifier.testTag("catalog.clearQuery")) {
                            MiniIconView(MiniIcon.Close, "清空搜索", tint = colors.onSurfaceVariant, size = 16.dp)
                        }
                    } else {
                        Spacer(Modifier.width(12.dp))
                    }
                } else {
                    Box(
                        target.clickable(role = Role.Button, onClick = onSearch),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("搜索工具", color = colors.onSurfaceVariant, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onSearch, Modifier.testTag("catalog.searchIcon")) {
                        MiniIconView(MiniIcon.Search, "搜索工具", tint = colors.onSurface, size = 22.dp)
                    }
                }
            }
            if (editing) {
                Spacer(Modifier.width(8.dp))
                DebugAction("catalog.cancel", "退出搜索", {
                    focus.clearFocus()
                    onCancel()
                }) { MiniIconView(MiniIcon.Close, null, tint = colors.onSurface, size = 22.dp) }
            }
        }
    }
}

// Keep menus in the panel window, including non-focusable system overlays.
@Composable
internal fun BoxScope.CatalogMenuOverlay(
    menu: CatalogMenu?,
    grid: Boolean,
    categories: List<String>,
    selected: Set<String>,
    compact: Boolean,
    onDismiss: () -> Unit,
    onSearch: () -> Unit,
    onFilter: (String?) -> Unit,
    onLayout: (Boolean) -> Unit,
) {
    if (menu != null) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDismiss))
    }
    for (kind in CatalogMenu.entries) {
        val layout = kind == CatalogMenu.Layout
        val origin = if (layout) TransformOrigin(1f, 0f) else TransformOrigin(0f, 1f)
        val position = if (layout) Alignment.TopEnd else Alignment.BottomStart
        BoxWithConstraints(
            Modifier.align(Alignment.Center).widthIn(max = if (layout) 1080.dp else 680.dp).fillMaxSize(),
        ) {
            val tight = maxHeight < 200.dp
            val offset = if (tight) 6.dp else 62.dp
            AnimatedVisibility(
                visible = menu == kind,
                modifier =
                    Modifier.align(position).padding(
                        top = if (layout) offset else 6.dp,
                        bottom = if (layout) 6.dp else offset,
                        start = 16.dp,
                        end = if (layout && maxWidth > 300.dp) 66.dp else 12.dp,
                    ),
                enter = fadeIn(tween(120)) + scaleIn(tween(170), initialScale = 0.82f, transformOrigin = origin),
                exit = fadeOut(tween(90)) + scaleOut(tween(110), targetScale = 0.94f, transformOrigin = origin),
            ) {
                Column(
                    Modifier
                        .width(if (layout) 224.dp else 204.dp)
                        .floatingSurface(RoundedCornerShape(22.dp), MiniTheme.floatingShadows.menu)
                        .verticalScroll(rememberScrollState())
                        .padding(6.dp),
                ) {
                    if (layout) {
                        MenuRow("网格", "catalog.layout.grid", grid, MiniIcon.Workbench) { onLayout(true) }
                        MenuRow("列表", "catalog.layout.list", !grid, MiniIcon.Menu) { onLayout(false) }
                        if (compact) MenuRow("搜索与筛选", "catalog.compactSearch", null, MiniIcon.Search, onSearch)
                    } else {
                        MenuRow("全部分类", "catalog.category.all", selected.isEmpty()) { onFilter(null) }
                        categories.forEach { category ->
                            MenuRow(category, "catalog.category." + category, category in selected) { onFilter(category) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    tag: String,
    checked: Boolean?,
    icon: MiniIcon? = null,
    onClick: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .testTag(tag)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (checked != null) selected = checked }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) MiniIconView(icon, null, tint = ink, size = 21.dp)
        Text(label, Modifier.weight(1f), color = ink, fontSize = 16.sp)
        if (checked == true) MiniIconView(MiniIcon.Check, null, tint = ink, size = 19.dp)
    }
}
