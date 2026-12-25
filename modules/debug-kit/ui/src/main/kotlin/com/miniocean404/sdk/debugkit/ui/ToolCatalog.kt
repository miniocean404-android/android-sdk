package com.miniocean404.sdk.debugkit.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.components.mini.MiniTheme
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Tool(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    @DrawableRes val icon: Int,
    val lightTint: Long,
    val darkTint: Long,
    val content: @Composable () -> Unit,
)

internal object ToolCatalog {
    private val settings = mutableStateListOf<@Composable () -> Unit>()
    private val tools = mutableStateListOf<Tool>()
    private val preferences =
        Tool("settings", "调试设置", "设置", "浮窗、面板和快捷入口", R.drawable.debug_tool_settings, 0xFF536980, 0xFFA9C1D9) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                settings.forEach { it() }
            }
        }
    private var selected by mutableStateOf<String?>(null)
    private var searching by mutableStateOf(false)
    private var query by mutableStateOf("")
    private var categories by mutableStateOf(emptySet<String>())
    private val saved = mutableMapOf<String, Map<String, List<Any?>>>()
    private val directory get() = tools + preferences
    private val active get() = directory.find { it.id == selected }

    fun register(
        id: String,
        title: String,
        category: String,
        description: String,
        @DrawableRes icon: Int,
        lightTint: Long = 0xFF087EBA,
        darkTint: Long = 0xFF5ACDFF,
        content: @Composable () -> Unit,
    ) {
        require(id.isNotBlank() && title.isNotBlank() && category.isNotBlank() && id != "settings")
        val tool = Tool(id, title, category, description, icon, lightTint, darkTint, content)
        val index = tools.indexOfFirst { it.id == id }
        if (index < 0) tools.add(tool) else tools[index] = tool
    }

    fun addSettings(content: @Composable () -> Unit) {
        if (content !in settings) settings.add(content)
    }

    fun openCleanupReport() {
        selected = "cleanup"
        DebugKitPanel.open()
    }

    private fun closeSearch() {
        searching = false
        query = ""
    }

    fun back(): Boolean {
        when {
            selected != null -> selected = null
            searching -> closeSearch()
            categories.isNotEmpty() -> categories = emptySet()
            else -> return false
        }
        return true
    }

    @Composable
    fun Frame(
        onBack: () -> Unit,
        onClose: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        val tool = active
        var menu by remember(tool) { mutableStateOf<CatalogMenu?>(null) }
        var grid by remember { mutableStateOf<Boolean?>(null) }
        var writing by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) {
            DebugUiPreferences.load("catalog.grid", "true", String::toBooleanStrict) { grid = it }
        }
        ToolBackHandler(menu != null) { menu = null }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val editing = tool == null && searching
            val compact = maxHeight < 224.dp
            Column(Modifier.widthIn(max = if (tool == null) 1080.dp else 700.dp).fillMaxSize()) {
                if (!editing) {
                    DebugTopBar(
                        tool?.title,
                        onBack,
                        onClose,
                        action =
                            if (tool != null) {
                                null
                            } else {
                                @Composable {
                                    LayoutAction { if (grid != null && !writing) menu = CatalogMenu.Layout }
                                }
                            },
                    )
                }
                Box(Modifier.weight(1f)) {
                    CompositionLocalProvider(LocalCatalogGrid provides (grid != false)) { content() }
                }
                if (tool == null && (!compact || editing)) {
                    SearchBar(
                        editing,
                        query,
                        categories.isNotEmpty(),
                        onFilter = { menu = CatalogMenu.Categories },
                        onSearch = { searching = true },
                        onQuery = { query = it },
                        onCancel = ::closeSearch,
                    )
                }
            }
            CatalogMenuOverlay(
                menu = menu,
                grid = grid != false,
                categories = directory.map { it.category }.distinct(),
                selected = categories,
                compact = compact && !editing,
                onDismiss = { menu = null },
                onSearch = {
                    menu = null
                    searching = true
                },
                onFilter = { value ->
                    categories =
                        when {
                            value == null -> emptySet()
                            value in categories -> categories - value
                            else -> categories + value
                        }
                },
                onLayout = { next ->
                    menu = null
                    if (grid != next && !writing) {
                        writing = true
                        scope.launch {
                            if (withContext(NonCancellable) { DebugUiPreferences.write("catalog.grid", next.toString()) }) grid = next
                            writing = false
                        }
                    }
                },
            )
        }
    }

    @Composable
    fun Home() {
        val tool = active
        val route = tool?.let { "detail." + it.id } ?: "home"
        key(route) {
            val parent = LocalSaveableStateRegistry.current
            val registry = remember { SaveableStateRegistry(saved.remove(route)) { parent?.canBeSaved(it) ?: true } }
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                if (tool == null) Directory() else tool.content()
            }
            // Dispose before descendants unregister their scroll and editor state.
            DisposableEffect(registry) { onDispose { saved[route] = registry.performSave() } }
        }
    }

    @Composable
    private fun Directory() {
        val tiles = LocalCatalogGrid.current && !searching
        val scroll = rememberSaveableStateHolder()
        val term = query.trim()
        val visible =
            directory.filter {
                (categories.isEmpty() || it.category in categories) &&
                    (it.title.contains(term, ignoreCase = true) || it.description.contains(term, ignoreCase = true))
            }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            if (visible.isEmpty()) {
                Column(
                    Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("没有匹配的工具")
                    TextButton({
                        query = ""
                        categories = emptySet()
                    }, Modifier.testTag("catalog.clear")) { Text("清除筛选") }
                }
                return@BoxWithConstraints
            }
            val columns =
                when {
                    !tiles || maxWidth < 280.dp -> GridCells.Fixed(1)
                    classifyWindowSize(maxWidth, maxHeight).widthClass == WindowWidthClass.Compact -> GridCells.Fixed(2)
                    else -> GridCells.Adaptive(176.dp)
                }
            val tag = if (tiles) "catalog.grid" else "catalog.list"
            scroll.SaveableStateProvider(if (searching) "search" else tag) {
                LazyVerticalGrid(
                    columns,
                    contentPadding = PaddingValues(start = 16.dp, top = if (searching) 12.dp else 8.dp, end = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (tiles) 16.dp else 4.dp),
                    modifier = Modifier.widthIn(max = if (tiles) 1080.dp else 700.dp).fillMaxSize().testTag(tag),
                ) {
                    items(visible, key = { it.id }) { tool -> ToolCard(tool, tiles) { selected = tool.id } }
                }
            }
            val page = MaterialTheme.colorScheme.surface
            val clear = page.copy(alpha = 0f)
            Spacer(Modifier.fillMaxWidth().height(8.dp).background(Brush.verticalGradient(listOf(page, clear))))
            Spacer(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(Brush.verticalGradient(listOf(clear, page))),
            )
        }
    }
}

private val LocalCatalogGrid = androidx.compose.runtime.compositionLocalOf { true }

@Composable
private fun ToolCard(
    tool: Tool,
    tiles: Boolean,
    onClick: () -> Unit,
) {
    val tint = Color(if (MiniTheme.isDark) tool.darkTint else tool.lightTint)
    val card = Modifier.fillMaxWidth().testTag("catalog.tool." + tool.id)
    val shadow = MiniTheme.floatingShadows.card
    if (tiles) {
        BoxWithConstraints(card.floatingSurface(RoundedCornerShape(24.dp), shadow).clickable(role = Role.Button, onClick = onClick)) {
            val inset = if (maxWidth < 150.dp) 14.dp else 20.dp
            Column(
                Modifier.fillMaxWidth().heightIn(min = maxOf(96.dp, maxWidth / 1.5f)).padding(inset),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(tool.title, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Icon(painterResource(tool.icon), null, Modifier.size(27.dp), tint = tint)
            }
        }
    } else {
        Row(
            card.heightIn(min = 66.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.floatingSurface(RoundedCornerShape(11.dp), shadow).padding(9.dp)) {
                Icon(painterResource(tool.icon), null, Modifier.size(23.dp), tint = tint)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(tool.title, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                Text(
                    tool.description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
