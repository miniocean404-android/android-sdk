# 调试版网络记录（`:shared:network`）

这个模块为本应用经过 `NetworkRecordingInterceptor` 的 OkHttp 请求生成 `NetworkRecord`，保存 URL、请求头和响应头、正文、状态码、耗时或失败阶段。正文超过字节上限时截断。

调试构建把记录和设置写入应用私有目录的 `network-records.json` 和 `network-record-settings.json`。发布构建提供普通客户端和 `NoOpNetworkRecordStore`，记录列表始终为空。可通过 `NetworkInspectorAvailability.debugEnabled` 判断当前构建是否支持记录。[客户端与存储的 Hilt 绑定](src/main/kotlin/com/miniocean404/sdk/shared/network/NetworkModule.kt)

通过 Maven 坐标 `com.miniocean404.sdk:network` 接入时保留 Gradle Module Metadata（`.module`）。Gradle 按宿主构建类型选择 `-debug.aar` 或 `-release.aar`。两个制品分别使用自己的 `BuildConfig.DEBUG`。

## 调用方式

- 发送请求时，在 Hilt 构造函数中注入 `@RecordedOkHttp client: OkHttpClient`，然后调用 `client.newCall(request).enqueue(callback)`。调试版为这个客户端安装记录拦截器。
- 查看记录时，注入 `NetworkRecordStore`，通过 `records`、`enabled` 和 `bodyLimitBytes` 三个 `StateFlow` 读取记录和设置。宿主可用 `buildCurl(record)` 生成可复制的 cURL 命令。
- 拦截器用 `append(record)` 追加记录，最多保留最近 1000 条。`clear()` 清空记录，`setPersistenceEnabled(false)` 会清空并停止记录，传入 `true` 可重新开启。`setBodyLimit(bytes)` 调整单段正文的截断上限，默认 8 KiB，可设范围为 512 字节至 128 KiB。

## 依赖与验证

复用方可以直接引入此模块。它使用 AndroidX Core KTX、Compose Runtime、OkHttp、Kotlin 协程和 kotlinx.serialization JSON。构建使用 Android Library、Hilt/KSP 和 Kotlin Serialization 插件。

从仓库根目录运行以下命令可构建调试版和发布版，并执行本机 JVM 测试。测试覆盖调试与发布构建的拦截器差异、正文截断与失败分类、重定向与重试计算、内存存储和 cURL 生成。模块内没有设备测试。验证页面显示和文件持久化，需要在真机或模拟器上运行调试版，通过上述客户端发出请求，然后查看记录能否在重启应用后恢复。

```powershell
.\gradlew.bat :shared:network:assembleDebug :shared:network:assembleRelease :shared:network:testDebugUnitTest :shared:network:testReleaseUnitTest
```
