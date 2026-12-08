# Android 窗口适配 SDK

`com.miniocean404.sdk:adaptive` 提供整窗与局部尺寸分级、折叠几何及避开铰链的单栏容器，最低 Android API 为 24。

## 接入与迁移

Mini Tool 通过 `includeBuild` 使用 SDK 源码。独立项目从候选 Maven 仓库消费 `implementation("com.miniocean404.sdk:adaptive:<版本>")`，将 `com.miniocean404.sdk` 绑定到本轮仓库。启用 Compose 编译，使用 `compileSdk` 37 和 `minSdk` 24，核心库脱糖关闭。完整的[独立样例](../../sdk-demo/README.md#窗口适配样例)包含源码、Gradle Module Metadata 和纯 POM 配置。

迁移时将原先的 `com.minitool:adaptive:1.0.0` 或 `project(":core:adaptive")` 换成新坐标，将 `com.minitool.adaptive.*` 换成 `com.miniocean404.sdk.adaptive.*`。窗口分级、折叠几何和避让容器调用方式一致。SDK 当前无自有 Android 资源，使用 `sdk_adaptive_` 资源前缀。继续使用 1.0.0 的项目可从[旧版交付](../legacy/adaptive/README.md)取得原 Maven ZIP、SHA-256 和独立样例。

## 公开入口

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow

@Composable
fun AppWindow(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAdaptiveWindow provides currentAdaptiveWindow()) {
        HingeSafePane(Modifier.fillMaxSize()) { content() }
    }
}
```

- `currentAdaptiveWindow()` 返回 `AdaptiveWindowInfo`。在 Activity 中随窗口尺寸、密度和折叠姿态更新。根部用 `LocalAdaptiveWindow` 向后代共享观察结果。独立 Compose 根也可直接调用。预览可显式提供 `AdaptiveWindowInfo`。
- `classifyWindowSize(width, height)` 接受有限非负的 dp，用于整窗和有界局部布局。返回的 `AdaptiveWindowSize` 保留原始值。`WindowWidthClass` 的断点为 600、840 dp，`WindowHeightClass` 的断点为 480、900 dp。
- `WindowHinge` 提供 `HingeOrientation`、位置、是否分隔、是否完全遮挡及是否半开。`AdaptiveWindowInfo.panesIn(rect)` 列出可用区域，`largestPaneIn(rect)` 取最大区域。输入和输出的 `DpRect` 采用相对于应用窗口原点的物理坐标。完全遮挡时分别返回空列表和 `null`。
- `HingeSafePane` 填满有界区域并把内容放在最大的连续区域。等面积时优先选上方，再选左方。内容可以跨越普通折痕。调用者决定系统栏、键盘和挖孔的避让范围。

## 验证

从 `android-sdk` 根目录执行：

```powershell
.\gradlew.bat :adaptive:assembleRelease :adaptive:testDebugUnitTest :adaptive:lintRelease
```

从 Mini Tool 根目录执行：

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :miniocean404-android-sdk:player-ui:testDebugUnitTest :feature:tvbox:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.minitool.app.AdaptiveToolHubTest"
```

窗口与折叠的宿主验收参见[设备用例](../../app/src/androidTest/kotlin/com/minitool/app/AdaptiveToolHubTest.kt)和[架构决策](../../.context/10-architecture/0011-window-adaptation-sdk.md)。源码恢复以切换前的 Mini Tool 集成提交 `4c42535` 为锚点。先处理依赖新版 `adaptive` 的播放器 SDK，再恢复旧模块和宿主调用。项目许可见[许可证](../../LICENSE)。
