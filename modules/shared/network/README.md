# 统一网络工厂（`:shared:network`）

`ManagedNetworkFactory` 按启动时确定的环境快照改写服务地址，逐跳处理重定向、凭证和签名。调用 `create()` 构造业务客户端；专用客户端可传入自己的 `OkHttpClient.Builder`，使用 `recordable = false` 退出抓包和 Mock。

原有 Hilt 注入点 `@RecordedOkHttp client: OkHttpClient` 继续提供普通客户端。Debug 变体安装 DebugKit。在实现 `EnvironmentOwner` 的宿主中，网络线程先等待环境启动完成，再进入记录器与 Mock。UI 线程使用 `enqueue()` 异步发起请求。

记录、限额与脱敏导出由 DebugKit 提供。Release 变体仅构建业务客户端。二进制接入时请保留 `com.miniocean404.sdk:network` 的 Gradle Module Metadata（`.module`），让宿主选择对应的 Debug 或 Release 制品。
