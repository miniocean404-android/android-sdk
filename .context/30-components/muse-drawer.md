# Muse 推挤抽屉

`WeDrawer` 从左侧推开整页。面板展开到宿主可用宽度的 80%，右侧留下 20% 的主页面。主页面和遮罩一起裁切，左侧圆角里露出面板底色。拖到半程时，页面右移宿主宽度的 40%，圆角为 24 dp。完全展开时圆角为 48 dp，收起时沿原路回到直角。

按[组件 SDK](../../modules/shared/components/README.md)接入 `com.miniocean404.sdk:components`，从 `com.miniocean404.sdk.components.muse` 导入 [WeDrawer](../../modules/shared/components/src/main/kotlin/com/miniocean404/sdk/components/muse/WeDrawer.kt)。给容器分配确定的可用宽度。面板底色取自 `MaterialTheme.colorScheme.background`，可用 `MiniTheme` 提供当前深浅色。需要页面原地模糊的全屏导航时，使用 [TabNavigationDrawer](../../modules/shared/components/README.md#设计系统)。

## 接入示例

示例中的 `BackHandler` 需要宿主直接依赖 `androidx.activity:activity-compose`。在 Compose Activity 的 `setContent { MuseDrawerExample() }` 中运行下面的页面。宿主通过 `drawerContent` 放入固定标题、可滚动菜单和底部搜索，通过 `content` 显示选中的页面。点击菜单按钮或右滑打开抽屉，搜索会筛选菜单，选中一项会更新页面并收起抽屉。

```kotlin
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.muse.WeDrawer
import com.miniocean404.sdk.components.muse.rememberWeDrawerState
import kotlinx.coroutines.launch

@Composable
fun MuseDrawerExample() {
    val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = colors) {
        val drawer = rememberWeDrawerState()
        val scope = rememberCoroutineScope()
        val pages = listOf("主要聊天", "动态", "点子", "目标", "资源库")
        var selected by rememberSaveable { mutableStateOf("资源库") }
        var query by rememberSaveable { mutableStateOf("") }

        BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
        WeDrawer(
            state = drawer,
            gestureEnabled = true,
            drawerContent = {
                Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(16.dp)) {
                    Text("Muse", color = colors.onSurface, style = MaterialTheme.typography.headlineMedium)
                    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                        items(pages.filter { it.contains(query, ignoreCase = true) }, key = { it }) { page ->
                            TextButton(onClick = {
                                selected = page
                                scope.launch { drawer.close() }
                            }) { Text(page) }
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("搜索") },
                        singleLine = true,
                    )
                }
            },
        ) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
                TextButton(onClick = { scope.launch { drawer.open() } }) { Text("打开菜单") }
                Text(selected, color = colors.onSurface, style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}
```

宿主在 `WeDrawer` 前注册示例中的 `BackHandler`，抽屉展开时返回键会收起它。详情页可以传入 `gestureEnabled = false`，把主区域横滑交给页面。手势判定打开时震动一次，程序调用 `open()` 和 `close()` 保持静默。

## 验证

在 SDK 根目录运行以下命令。第二条需要连接设备或模拟器。

```powershell
.\gradlew.bat :shared:components:testDebugUnitTest --tests com.miniocean404.sdk.components.muse.WeDrawerLogicTest
.\gradlew.bat :shared:components:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.miniocean404.sdk.components.muse.WeDrawerInteractionTest"
```

[本地测试](../../modules/shared/components/src/test/kotlin/com/miniocean404/sdk/components/muse/WeDrawerLogicTest.kt)驱动真实拖动状态，检查关闭、半程、全开和逆向收起时的位移、圆角及松手判定。[设备测试](../../modules/shared/components/src/androidTest/kotlin/com/miniocean404/sdk/components/muse/WeDrawerInteractionTest.kt)使用独立的 Compose Activity，通过真实触摸和画面取样检查双向拖动、上下圆角和深浅主题，并覆盖宿主宽度变化、程序展开、系统返回和关闭后的首次点击与滚动。
