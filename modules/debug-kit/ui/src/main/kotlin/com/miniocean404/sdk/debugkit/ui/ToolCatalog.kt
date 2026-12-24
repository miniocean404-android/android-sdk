package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.components.mini.MiniIcon
import com.miniocean404.sdk.components.mini.MiniIconView
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Tool(
    val id: String,
    val title: String,
    val category: String,
    val content: @Composable () -> Unit,
)

internal object ToolCatalog {
    private val settings = mutableStateListOf<@Composable () -> Unit>()
    private val tools =
        mutableStateListOf(
            Tool("settings", "调试设置", "设置") {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    settings.forEach { it() }
                }
            },
        )
    private var selected by mutableStateOf<String?>(null)
    private var query by mutableStateOf("")
    private var category by mutableStateOf<String?>(null)
    private val saved = mutableMapOf<String, Map<String, List<Any?>>>()

    fun register(
        id: String,
        title: String,
        category: String,
        content: @Composable () -> Unit,
    ) {
        require(id.isNotBlank() && title.isNotBlank() && category.isNotBlank() && id != "settings")
        val tool = Tool(id, title, category, content)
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

    fun back(): Boolean {
        when {
            selected != null -> selected = null
            query.isNotEmpty() -> query = ""
            else -> return false
        }
        return true
    }

    @Composable
    fun Home() {
        val tool = tools.find { it.id == selected }
        val route = tool?.let { "detail." + it.id } ?: "home"
        key(route) {
            val parent = LocalSaveableStateRegistry.current
            val registry =
                remember {
                    SaveableStateRegistry(saved.remove(route)) { parent?.canBeSaved(it) ?: true }
                }
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        if (tool == null) Directory() else tool.content()
                    }
                }
            }
            // Dispose before descendants unregister their scroll and editor state.
            DisposableEffect(registry) { onDispose { saved[route] = registry.performSave() } }
        }
    }

    @Composable
    private fun Directory() {
        var grid by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(Unit) { DebugUiPreferences.load("catalog.grid", "true", String::toBooleanStrict) { grid = it } }
        val scope = rememberCoroutineScope()
        val tiles = grid != false && query.isBlank()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns =
                when {
                    !tiles || maxWidth < 280.dp -> GridCells.Fixed(1)
                    classifyWindowSize(maxWidth, maxHeight).widthClass == WindowWidthClass.Compact -> GridCells.Fixed(2)
                    else -> GridCells.Adaptive(176.dp)
                }
            val visible =
                tools.filter {
                    (category == null || it.category == category) && it.title.contains(query.trim(), ignoreCase = true)
                }
            LazyVerticalGrid(
                columns,
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(if (tiles) 16.dp else 6.dp),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            if (isSystemInDarkTheme()) Color.Black else Color(0xFFF9F9F9),
                        ).testTag(if (tiles) "catalog.grid" else "catalog.list"),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "全部工具",
                                Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleLarge,
                            )
                            TextButton(
                                enabled = grid != null && query.isBlank(),
                                onClick = {
                                    val next = grid == false
                                    grid = null
                                    scope.launch {
                                        if (withContext(NonCancellable) { DebugUiPreferences.write("catalog.grid", next.toString()) }) {
                                            grid = next
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("catalog.layout"),
                            ) { Text(if (grid == false) "切换网格" else "切换列表") }
                        }
                        OutlinedTextField(
                            query,
                            { query = it },
                            Modifier.fillMaxWidth().testTag("catalog.search"),
                            label = { Text("搜索工具") },
                            singleLine = true,
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (listOf(null) + tools.map { it.category }.distinct()).forEach { value ->
                                FilterChip(
                                    category == value,
                                    { category = value },
                                    { Text(value ?: "全部") },
                                    modifier = Modifier.testTag("catalog.category." + (value ?: "all")),
                                )
                            }
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("没有匹配的工具", color = MaterialTheme.colorScheme.onSurface)
                            TextButton({
                                query = ""
                                category = null
                            }, Modifier.testTag("catalog.clear")) { Text("清除筛选") }
                        }
                    }
                }
                items(visible, key = { it.id }) { tool -> ToolCard(tool, tiles) { selected = tool.id } }
            }
        }
    }
}

@Composable
private fun ToolCard(
    tool: Tool,
    tiles: Boolean,
    onClick: () -> Unit,
) {
    val icon =
        when (tool.id) {
            "settings" -> MiniIcon.Settings
            "network" -> MiniIcon.Network
            "log", "logcat" -> MiniIcon.Terminal
            "mock" -> MiniIcon.Filter
            "environment" -> MiniIcon.Server
            else -> MiniIcon.Workbench
        }
    val iconView: @Composable () -> Unit = {
        MiniIconView(
            icon,
            null,
            tint =
                when (icon) {
                    MiniIcon.Network -> Color(0xFF29A78E)
                    MiniIcon.Terminal -> Color(0xFF9272DD)
                    MiniIcon.Server -> Color(0xFFCE9229)
                    else -> MaterialTheme.colorScheme.primary
                },
            size = 27.dp,
        )
    }
    Surface(
        onClick,
        Modifier.fillMaxWidth().testTag("catalog.tool." + tool.id),
        shape = RoundedCornerShape(if (tiles) 24.dp else 12.dp),
        color = if (isSystemInDarkTheme()) Color(0xFF303030) else Color.White,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        if (tiles) {
            Column(Modifier.heightIn(min = 96.dp).aspectRatio(1.5f).padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(tool.title, style = MaterialTheme.typography.titleMedium)
                iconView()
            }
        } else {
            Row(
                Modifier.heightIn(min = 64.dp).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                iconView()
                Text(tool.title, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
