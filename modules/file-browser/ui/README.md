# 文件夹浏览界面

依赖 `com.miniocean404.sdk:file-browser-ui`，已传递引入 [核心](../core/README.md)。使用 Compose Activity，在有界容器内调用。

```kotlin
import com.miniocean404.sdk.filebrowser.ui.FileBrowserScreen

FileBrowserScreen(onBack = onBack)
```

默认从“浏览”进入，通过系统选择器授权目录。可选参数 `initialTreeUri` 接受宿主已获得授权的 SAF 树 URI。界面不持久化系统授权。默认用带临时只读授权的 `ACTION_VIEW` 打开文件，传入 `onOpenFile` 可由宿主自行处理 `FileEntry`。系统返回逐层返回至浏览页，再调用 `onBack`。

- 目录中可点击面包屑、切换宫格与列表、按名称、大小、时间或类型排序。提供方允许时可创建文件夹。
- 最近、搜索、收藏和分类均限于当前授权树。最近按修改日期分组。长按项目或点列表爱心可切换收藏，收藏 URI 存在应用私有 Preferences DataStore。更换授权根目录后仅展示仍属当前树的收藏。外部修改后通过“更多”刷新。
- 使用 adaptive 的 `HingeSafePane` 避让铰链，按父容器宽度显示 2、3 或 6 个分类列。低高度窗口将最近与浏览入口放入更多菜单。宿主可通过 `LocalAdaptiveWindow` 共享折叠状态。

从 SDK 根目录执行 `./gradlew :file-browser-core:testDebugUnitTest :file-browser-ui:assembleDebug :file-browser-ui:lintDebug`。设备验证时选择测试目录，检查读写授权、只读目录、返回与搜索、横竖屏和铰链遮挡。
