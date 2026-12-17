# Compose 组件 SDK

在 Compose 模块中引入与其他 SDK 库同版本的 `com.miniocean404.sdk:components`。日期与时间控件在 API 24、25 需要 Core Library Desugaring。宿主启用 `isCoreLibraryDesugaringEnabled` 并引入 `com.android.tools:desugar_jdk_libs_nio:2.1.5`。

同一个 AAR 提供以下六组组件。除 Backdrop 外，Kotlin 包名均以 `com.miniocean404.sdk.components` 开头，后接目录名。

| 目录 | 用途 | 代表组件 |
| --- | --- | --- |
| [avbox](src/main/kotlin/com/miniocean404/sdk/components/avbox) | AVBox 顶栏、导航、设置与弹层 | `AppTopBarScaffold`、`OverlaySheet` |
| [weui](src/main/kotlin/com/miniocean404/sdk/components/weui) | 微信风格控件、页面容器和表单 | `WeButton`、`WeDialog` |
| [mini](src/main/kotlin/com/miniocean404/sdk/components/mini) | 自定义主题、图标、通用控件和标签页抽屉 | `MiniCard`、`MiniTextField`、`TabNavigationDrawer` |
| [tool](src/main/kotlin/com/miniocean404/sdk/components/tool) | 黑白灰工具页、胶囊按钮和卡片 | `ToolButton`、`ToolCard` |
| [backdrop](src/main/kotlin/com/miniocean404/sdk/components/backdrop) | 背景取样、模糊和玻璃效果，保留 `com.kyant.backdrop` 包名 | `rememberLayerBackdrop`、`drawBackdrop` |
| [muse](src/main/kotlin/com/miniocean404/sdk/components/muse) | 旧版推挤式抽屉 | `WeDrawer` |

资源通过 `com.miniocean404.sdk.components.R` 访问，统一使用 `sdk_components_` 前缀。

## 设计系统

此 Android Library 提供 Compose 页面的主题、图标、控件和手势。页面用 `MiniTheme` 包裹内容，传入宿主保存的 `ThemeMode`。可选值为 `System`、`Light` 和 `Dark`。

```kotlin
import com.miniocean404.sdk.components.mini.MiniTheme
import com.miniocean404.sdk.components.weui.ext.WePage
import com.miniocean404.sdk.components.weui.ext.WeTopBar

MiniTheme(themeMode = themeMode) {
    WePage {
        WeTopBar(title = "工具", onBack = onBack)
        content()
    }
}
```

微信风格控件在 [weui](src/main/kotlin/com/miniocean404/sdk/components/weui)，页面容器、系统栏间距和反馈控件在 [weui/ext](src/main/kotlin/com/miniocean404/sdk/components/weui/ext)。公共控件从 [MiniTheme](src/main/kotlin/com/miniocean404/sdk/components/mini/MiniTheme.kt) 读取语义色、字级和浮层投影。`MiniButton` 复用 `WeButton`，`ToolButton` 使用工具页色板。[WeUI 来源与迁移范围](../../../.context/30-components/weui.md) · [第三方声明](src/main/resources/META-INF/miniocean404-sdk/components/THIRD_PARTY_NOTICES.txt)

- 玻璃顶栏和按钮可以共用 `rememberLayerBackdrop()` 创建的图层。背景通过 `layerBackdrop` 记录内容，前景通过 `drawPlainBackdrop` 取样绘制。[Backdrop 接入示例](../../../.context/30-components/backdrop.md)
- 标签页需要右滑展开、左滑关闭全屏导航时，用 `rememberTabNavigationDrawerState()` 持有状态，向 `TabNavigationDrawer` 传入页面 `content`、导航菜单 `navigation` 和底部操作 `actions`。页面在原位随开度模糊，抽屉入口逐渐清晰。停稳后底部操作原地淡入，关闭时原地淡出。若从抽屉直接进入另一页，在发起页面转场前调用 `retainOpenForExit()` 保留离场画面。恢复时抽屉为关闭状态，宿主重用尚在合成的来源页时调用 `resetAfterExit()`。[当前标签页抽屉](src/main/kotlin/com/miniocean404/sdk/components/mini/drawer/TabNavigationDrawer.kt)
- 页面需要右滑推开主内容时，可复用 Muse 的 `WeDrawer`，通过 `drawerContent` 和 `content` 传入面板和页面。示例演示了固定标题、可滚动菜单和底部搜索。[Muse 推挤抽屉接入示例](../../../.context/30-components/muse-drawer.md)

## AVBox 控件

TVBox 和播放器可复用 [AVBox 组件](src/main/kotlin/com/miniocean404/sdk/components/avbox) 中的顶栏、导航栏、搜索框、设置行和弹层。控件和设计系统共用玻璃背景图层。

- 向 [AppTopBarScaffold](src/main/kotlin/com/miniocean404/sdk/components/avbox/EdgeToEdgeTopBar.kt) 传入 `LiquidGlassConfig`，用内容回调给出的顶部间距避开顶栏。顶栏在 `controlsEnabled` 开启且设备为 Android 12（API 31）或以上时启用玻璃背景。
- 用 [SheetHostScaffold](src/main/kotlin/com/miniocean404/sdk/components/avbox/OverlaySheet.kt) 包住导航内容。子页面调用 `OverlaySheet` 并传入关闭回调和内容，宿主把弹层显示在导航之上。

## 验证

从 SDK 根目录运行以下命令。单测覆盖抽屉判定、分段指示器和头图布局。第二条命令需要连接真机或模拟器，验证背景取样、抽屉、滚动和滑块交互。

`SettingsSliderRowInteractionTest` 检查拖动时更新值、松手触发一次完成回调、外部重设值和离散步进。[滑块交互测试](src/androidTest/kotlin/com/miniocean404/sdk/components/avbox/SettingsSliderRowInteractionTest.kt)

```powershell
.\gradlew.bat :shared:components:assembleRelease :shared:components:testDebugUnitTest :shared:components:lintRelease
.\gradlew.bat :shared:components:connectedDebugAndroidTest
```
