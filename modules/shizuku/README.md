# Shizuku 系统权限底座

其他 Android 项目可以复用此模块查询 Shizuku 状态、申请用户授权和执行预注册的只读系统查询。应用列表结果会遮盖包名。模块提供 Hilt 绑定，其 Manifest 随宿主合并 Shizuku Provider、权限和管理端可见性声明。

宿主依赖 `:shizuku`，通过 Hilt 注入 `ShizukuRepository` 与 `ShizukuCommandExecutor`。

1. 调用 `readStatus()` 判断管理端、服务和授权状态。
2. 在需要授权时，由用户操作触发 `requestPermission()`，处理授予、拒绝、超时和失败。
3. 调用 `execute(ShizukuCommandId.DeviceInfo)` 等白名单操作，按 `ShizukuCommandResult` 展示数据或失败原因。

从仓库根目录运行 `.\gradlew.bat :shizuku:testDebugUnitTest` 可独立验证状态推导、命令目录、输出解析与脱敏。端到端授权验证需要设备已启动 Shizuku 服务。
