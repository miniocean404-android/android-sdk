# 文件夹浏览核心

依赖 `com.miniocean404.sdk:file-browser-core`。最低 API 24，无 Compose、存储权限声明或全盘访问要求。宿主通过系统文件夹选择器获取树 URI 和访问授权，授权生命周期由宿主管理。

```kotlin
import com.miniocean404.sdk.filebrowser.FileBrowser
import com.miniocean404.sdk.filebrowser.FileCategory
import com.miniocean404.sdk.filebrowser.FileSort
import com.miniocean404.sdk.filebrowser.queryFiles

val browser = FileBrowser(context.contentResolver)
val root = browser.root(treeUri)
val children = browser.list(root)
val pictures = browser.list(root, recursive = true)
    .queryFiles(category = FileCategory.Images, sort = FileSort.Modified, descending = true)
```

在协程中调用。目录读取和创建在 IO 线程执行，递归枚举会读取整棵授权树并按 URI 去重。大型目录的排序和筛选应放在后台。名称、MIME 类型和文档 ID 必须存在，未知时间和大小返回空值。来源按祖先目录或文件名识别，无法保证识别所有设备的自定义来源。

`browser.createFolder(directory, name)` 仅在提供方声明目录可创建时可用，返回提供方实际分配的文档 URI。提供方仍可能拒绝写入。调用方处理 `IOException`、`SecurityException`、`UnsupportedOperationException` 和无效输入的 `IllegalArgumentException`。不要将文档 ID 当作磁盘路径。
