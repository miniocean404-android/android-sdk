# Compose 背景取样与效果

Backdrop 把一个 Compose 区域的内容绘制到另一个区域，适用于覆盖页面的工具栏、玻璃按钮和面板。按[组件 SDK](../../modules/shared/components/README.md)接入 `com.miniocean404.sdk:components`。[源码](../../modules/shared/components/src/main/kotlin/com/miniocean404/sdk/components/backdrop)保留 `com.kyant.backdrop` 包名，多个前景控件可以共用同一个图层。

1. 在背景和前景的共同父级调用 `rememberLayerBackdrop()`。
2. 在背景内容上应用 `Modifier.layerBackdrop(backdrop)`，记录需要取样的区域。
3. 在前景控件上应用 `Modifier.drawPlainBackdrop(backdrop, shape, effects)`，传入形状和效果。需要高光或内外阴影时使用 `drawBackdrop`。

背景需要先绘制，前景才能取到正确的内容。下例将页面顶部的背景取样用于玻璃顶栏。模糊半径以像素计，模糊效果从 Android 12（API 31）起可用，运行时着色器从 Android 13（API 33）起可用。

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur

@Composable
fun GlassToolbarPage(page: @Composable () -> Unit, toolbar: @Composable () -> Unit) {
    val backdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) { page() }
        Box(
            Modifier.fillMaxWidth().height(56.dp).drawPlainBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = { blur(12.dp.toPx()) },
            ),
        ) { toolbar() }
    }
}
```

## 验证

连接设备后，从 SDK 根目录运行[背景取样测试](../../modules/shared/components/src/androidTest/kotlin/com/miniocean404/sdk/components/backdrop/BackdropSamplingTest.kt)，检查图层是否跟随内容更新。另见 [AVBox 控件](../../modules/shared/components/README.md#avbox-控件)和[随库分发的第三方声明](../../modules/shared/components/src/main/resources/META-INF/miniocean404-sdk/components/THIRD_PARTY_NOTICES.txt)。

```powershell
.\gradlew.bat :shared:components:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.kyant.backdrop.BackdropSamplingTest"
```
