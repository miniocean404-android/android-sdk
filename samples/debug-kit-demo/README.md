# DebugKit 接入样例

Debug 和 QA 共用宿主工厂。Debug 先启动 DebugKit Provider，QA 通过较高的 `initOrder` 先启动业务工厂。两种顺序都在同一个 `EnvironmentStartup` 上等待 Room 校验分区后再创建请求。Release 只绑定正式服务和普通网络客户端。正式服务使用保留域名 `production.example.invalid`。

## 本地验收

从 `samples` 构建运行 `:debug-kit-demo:connectedDebugAndroidTest`。使用 `-PdebugKitTestBuildType=qa :debug-kit-demo:connectedQaAndroidTest` 检查另一个启动顺序。首次安装的默认业务环境为 `production`。注册测试通过进程中的业务工厂发出请求，测试传输只连接回环地址并校验证书。端口 38443 须空闲。

在 Android 设备上验证真实重启时，先结束 instrumentation，再操作样例的环境面板。记录页面 `demo.pid`、`demo.environment`、`demo.target`、`demo.partition`。测试模式选择设备 A，默认 HTTPS。手动改为 HTTP 时，只有 `http://localhost:38443/test/` 且使用测试 SN 能通过校验。切到设备 B，再切回 A，比较 PID 和分区。恢复到相同的环境、协议和 SN 后，应读回原 Room 分区。选择正式模式后应恢复正式地址与宿主身份。

每次切换后，可在 PowerShell 运行下列命令复验冷启动首请求。分别以 `test / TEST-0001`、`test / TEST-0002`、`production / HOST-0000` 为参数。测试会从已提交配置启动业务，向本地服务发送第一笔注册请求，同时核对数据库、注册参数、业务 SN 请求头和签名。

```powershell
adb shell am instrument -w -e class 'com.miniocean404.sdkdemo.debugkit.RegistrationTest#firstRegistrationUsesTheRestoredProcessSnapshotAndDatabase' -e environment test -e serial TEST-0001 com.miniocean404.sdkdemo.bootstrap.test/androidx.test.runner.AndroidJUnitRunner
```

在测试环境添加已启用的受管 Mock 规则（服务 `api`、方法 `GET`、逻辑路径 `/register`、响应码 207），打开该环境的 Mock 总开关。给上述命令加 `-e mockStatus 207`，将断言首请求得到指定响应，回环服务器接收次数为零。关闭 Mock 后再执行真实注册验证。
