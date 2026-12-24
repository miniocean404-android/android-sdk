# DebugKit 手机端接入

应用只在 Debug 和 QA 引入 `com.miniocean404.sdk:debug-kit-ui`。QA 启用混淆，应用及参与 QA 的业务库对缺少 QA 的依赖使用 `matchingFallbacks += "debug"`。Release 不引入调试库、测试预设、入口或调试 Manifest。消费本地制品时保留 Gradle Module Metadata，让 [network](../shared/network/README.md) 匹配构建类型。

## 启动和业务接入

参考 [样例 Application](../../samples/debug-kit-demo/src/diagnostic/kotlin/com/miniocean404/sdkdemo/debugkit/SampleApplication.kt)。在诊断变体的 Application 实现 `DebugKitOwner`，用 `by lazy` 保存唯一的 `DebugKit`。Provider 可能先于 Application.onCreate 或业务工厂触发启动。依赖环境的工作协程等待 `environmentStartup.await()`，主线程只展示加载状态或恢复入口。不要在 `openResources` 中等待自身的启动结果。

- `EnvironmentPresets` 定义正式默认值、环境 ID 和服务源地址。测试模式、业务 SN 和明文服务须由宿主分别登记。测试环境缺失时禁用测试模式。HTTP 仍受 Android 网络安全策略限制。
- `openResources` 用传入的已校验快照创建业务工厂、检查目标库并注册[分区资源](../infrastructure/storage/README.md)。`stopRequests` 拒绝新请求并取消在途工作。跨进程共享写入时，`blockingProcesses` 返回尚未停写的进程。中转进程只负责交接，业务初始化须限定在主进程。
- 使用 [统一工厂](../shared/network/README.md) 或 [自建 OkHttp 工厂](../../samples/custom-okhttp-demo/README.md)。可选的 [ASM 插件](gradle-plugin/README.md) 只增加抓包覆盖。单独注册的第三方客户端不能据此获得宿主的凭证或设备身份。
- 业务配置按分区保留。切换不会清空历史数据。环境管理中的清理只操作已登记、能确认归属并能停写的资源。清理当前分区后会重启并显示逐项结果。
- 调试配置、交接记录和偏好分别保存在 `noBackupFilesDir/debug-kit` 的 MMKV 实例。生效版本只由交接记录决定。恢复时可以显式使用已验证的交接备份，不会重放清理。旧抓包文件导入失败时可隔离保留原件，再从网络抓包页重试。

## 验收

[启动和注册样例](../../samples/debug-kit-demo/README.md) 使用回环服务检查首请求、签名与数据库分区。正式包检查使用 [Test-DebugKitRelease.ps1](../../scripts/Test-DebugKitRelease.ps1)，为常规和关闭压缩的 Release 分别传入实际 APK 和依赖报告。宿主原本使用的权限须逐项核实。
