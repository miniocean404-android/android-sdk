# 主题与最近使用（`:shared:datastore`）

这个模块保存全局主题和最近打开的工具。`DataStoreModule` 用应用的 Context 提供一个 Hilt 单例 `DataStore<Preferences>`，配置名为 `settings.preferences_pb`。两个仓库共用这份偏好数据。[DataStore 配置](src/main/kotlin/com/miniocean404/sdk/shared/datastore/DataStoreModule.kt)

## 调用方式

调用方通过 Hilt 构造函数注入仓库，订阅对应的 `Flow`，在协程中写入。宿主写入稳定的字符串标识，读取时按自己的工具目录过滤已下架的标识。

| 仓库 | 读取 | 写入 |
| --- | --- | --- |
| `ThemeRepository` | `themeMode: Flow<ThemeMode>`，未设置时跟随系统 | `setThemeMode(mode)`，保存跟随系统、浅色或深色 |
| `RecentToolsRepository` | `recentTools: Flow<List<String>>`，最近使用的排在最前 | `recordUse(toolId, usedAtMillis)`，按毫秒记录使用时间。重复打开会将该工具移到首位，最多保留 6 个不同工具 |

## 依赖与验证

模块依赖 `:shared:components` 的 `ThemeMode`，宿主需启用 Core Library Desugaring 并使用 `com.android.tools:desugar_jdk_libs_nio:2.1.5`。外部依赖有 AndroidX Core KTX、Preferences DataStore、Kotlin 协程 Android 库和 kotlinx.serialization JSON。构建使用 Android Library、Hilt/KSP 和 Kotlin Serialization 插件。

从仓库根目录运行以下命令可构建模块并运行两组测试，验证最近使用条目的 JSON 编解码、额外字段兼容、旧记录恢复和去重置顶。模块内没有设备测试。验证主题和最近使用能否在应用重启后恢复，需要真机或模拟器。

```powershell
.\gradlew.bat :shared:datastore:assembleDebug :shared:datastore:testDebugUnitTest
```
