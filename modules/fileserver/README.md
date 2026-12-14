# 静态服务核心

Android 宿主可以单独依赖 `:fileserver` 启动 HTTP 文件服务。宿主决定哪些存储卷可以共享，提供 Web 资源并管理启停。核心负责 HTTP 路由、卷内路径校验、文件操作、分段下载、密码与会话确认，以及最近 500 条访问日志。

## 接入

在宿主模块的 `dependencies` 中添加 `implementation(project(":fileserver"))`，启用 Core Library Desugaring 并使用 `com.android.tools:desugar_jdk_libs_nio:2.1.5`，在 Android Manifest 中声明 `android.permission.INTERNET`。下面的例子从指定目录下的 `web/` 读取网页，只共享调用方传入的一个目录。

```kotlin
import com.miniocean404.sdk.fileserver.FileServerRuntime
import com.miniocean404.sdk.fileserver.RuntimeConfig
import com.miniocean404.sdk.fileserver.StorageVolume
import com.miniocean404.sdk.fileserver.WebAssetServer
import fi.iki.elonen.NanoHTTPD
import java.io.File

fun startFileServer(
    sharedDirectory: File,
    assetDirectory: File,
    port: Int,
    config: RuntimeConfig,
): FileServerRuntime {
    val server = FileServerRuntime(
        webAssets = WebAssetServer(
            assetReader = { path -> File(assetDirectory, path).takeIf(File::isFile)?.inputStream() },
            root = "web",
        ),
        volumesProvider = { listOf(StorageVolume("shared", "共享文件", sharedDirectory)) },
        port = port,
    )
    server.applyConfig(config)
    server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
    return server
}
```

在宿主取得存储授权后启动服务，服务生命周期结束时调用 `server.stop()`。`RuntimeConfig` 指定密码开关、`PasswordDigest`、二次确认和单文件上传上限。启用二次确认时，宿主从 `server.pendingAccesses` 取出申请，通过 `server.sessions.approve(token)` 或 `deny(token)` 处理。运行中可用 `applyConfig` 更新这些设置。

## 目录边界

- `src/main/kotlin/com/miniocean404/sdk/fileserver/` 包含 `FileServerRuntime`、`StorageVolume` 和文件、会话、日志规则。`WebAssetReader.open(path)` 收到含资源根目录前缀的相对路径，资源缺失时返回 `null`。
- `src/test/kotlin/com/miniocean404/sdk/fileserver/` 包含规则测试和真实 HTTP 测试。Android 前台服务、权限申请、DataStore、Compose 页面和打包网页由宿主提供。

## 独立验证

从仓库根目录运行以下命令。HTTP 测试使用临时存储卷、临时 Web 资源和系统分配的端口，覆盖上传、访问授权、访问日志和网页资源路由。[运行时测试](src/test/kotlin/com/miniocean404/sdk/fileserver/FileServerRuntimeTest.kt)

```powershell
.\gradlew.bat :fileserver:testDebugUnitTest
```
