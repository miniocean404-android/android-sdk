# Android 窗口适配 SDK

`com.miniocean404.sdk:adaptive` 提供整窗与局部尺寸分级、折叠几何及避开铰链的单栏容器，最低 Android API 为 24。

## 接入与迁移

Mini Tool 通过 `includeBuild` 使用 SDK 源码。独立项目从候选 Maven 仓库消费 `implementation("com.miniocean404.sdk:adaptive:<版本>")`，将 `com.miniocean404.sdk` 绑定到本轮仓库。启用 Compose 编译，使用 `compileSdk` 37 和 `minSdk` 24，核心库脱糖关闭。完整的[独立样例](../../samples/README.md#窗口适配样例)包含源码、Gradle Module Metadata 和纯 POM 配置。

迁移时将原先的 `com.minitool:adaptive:1.0.0` 或 `project(":core:adaptive")` 换成新坐标，将 `com.minitool.adaptive.*` 换成 `com.miniocean404.sdk.adaptive.*`。窗口分级、折叠几何和避让容器调用方式一致。SDK 当前无自有 Android 资源，使用 `sdk_adaptive_` 资源前缀。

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

## 窗口分级与折叠几何

[`currentAdaptiveWindow()`](src/main/kotlin/com/miniocean404/sdk/adaptive/AdaptiveWindow.kt) 读取 `LocalWindowInfo.current.containerSize`，按当前密度将像素转为 dp。在 Activity 中按生命周期收集 Jetpack WindowManager 的 `FoldingFeature`。窗口尺寸、密度或折叠姿态变化时更新 `AdaptiveWindowInfo`。根部用 `LocalAdaptiveWindow` 共享结果，独立 Compose 根也可直接调用，预览可显式提供窗口信息。

- **整窗与局部尺寸**　[`classifyWindowSize(width, height)`](src/main/kotlin/com/miniocean404/sdk/adaptive/AdaptiveWindowSize.kt) 接受有限非负的 dp，保留小数。整窗用当前窗口尺寸，内嵌区域用自身的有界测量结果。宽度以 600、840 dp 分级，高度以 480、900 dp 分级。达到第一档进入 `Medium`，达到第二档进入 `Expanded`，其余为 `Compact`。[Android 窗口尺寸等级](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes)
- **坐标**　[`WindowHinge`](src/main/kotlin/com/miniocean404/sdk/adaptive/WindowHinge.kt) 记录方向、位置、分隔、完全遮挡和半开状态。AndroidX 的 [`bounds`](https://developer.android.com/reference/kotlin/androidx/window/layout/DisplayFeature#bounds()) 以应用窗口为原点。传给 `AdaptiveWindowInfo.panesIn(rect)` 的 `DpRect` 和返回的区域都沿用该原点。嵌入组件使用它在窗口中的实测矩形，不叠加自由窗口在桌面上的偏移。
- **区域选择**　`panesIn` 沿分隔折线和完全遮挡的铰链切分可用区域，零宽分隔线也参与切分，普通折痕允许跨越。`largestPaneIn(rect)` 优先取面积最大的一块，等面积时先选上方，再选左方。完全遮挡时二者分别返回空列表和 `null`。
- **单栏布局**　[`HingeSafePane`](src/main/kotlin/com/miniocean404/sdk/adaptive/HingeSafePane.kt) 填满有界区域，将内容放在最大的连续区域。调用方决定系统栏、键盘和挖孔的避让范围。

## 验证

从 `android-sdk` 根目录执行：

```powershell
.\gradlew.bat :adaptive:assembleRelease :adaptive:testDebugUnitTest :adaptive:lintRelease
```

[本地测试](src/test/kotlin/com/miniocean404/sdk/adaptive/AdaptiveWindowTest.kt)覆盖两个轴的边界、非整 dp、零厚度折线、多个铰链、嵌入区域及等面积选择。[播放器布局](../player/ui/advanced/README.md#窗口适配) · [许可证](../../LICENSE)
