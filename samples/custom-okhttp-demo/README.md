# 自建 OkHttp 工厂

此示例是无界面 Android 宿主。工厂接收宿主启动时确定的 `EnvironmentSnapshot` 和按执行顺序排列的业务拦截器。Debug 与 QA 共用 `src/diagnostic`，Release 直接从业务 builder 构建普通客户端，关闭 R8 也可检查隔离效果。

第一个应用拦截器仅给请求绑定快照。工厂通过 `precedingInterceptors = 1` 将记录与 Mock 放在该阶段之后。鉴权、令牌刷新等可能发起网络请求的业务拦截器全部排在 Mock 后，保持传入顺序。宿主需要在最终构建点安装。遇到无法识别业务阶段的外部 builder，可使用 `DebugNetwork.installCapture(builder)`，只提供抓包。独立创建的客户端须自行选择接入。

## 源码与发布制品

在 SDK 根目录运行 PowerShell 命令。JVM 用例访问本地回环 HTTP 服务，覆盖普通客户端、显式安装、派生后重复安装及 Mock 短路。设备用例调用实际装入的宿主工厂，检查回环响应和记录增量。

```powershell
$tasks = ':custom-okhttp-demo:testDebugUnitTest', ':custom-okhttp-demo:testQaUnitTest', ':custom-okhttp-demo:assembleRelease'
.\samples\gradlew.bat -p samples -PsdkMode=source @tasks
.\samples\gradlew.bat -p samples -PsdkMode=source -PdebugKitTestBuildType=qa :custom-okhttp-demo:connectedQaAndroidTest

$repo = Join-Path $PWD 'build/custom-okhttp-maven'
$version = '0.1.0-custom01'
.\scripts\Publish-SdkCandidate.ps1 -Module infrastructure-environment,debug-kit-core,debug-kit-okhttp -Repository $repo -Version $version
$binary = '-PsdkMode=binary', "-PsdkRepository=$repo", "-PsdkVersion=$version"
.\samples\gradlew.bat -p samples @binary @tasks
.\samples\gradlew.bat -p samples @binary -PdebugKitTestBuildType=qa :custom-okhttp-demo:connectedQaAndroidTest
```

发布脚本要求干净检出与空候选目录。二进制模式直接解析 `com.miniocean404.sdk:debug-kit-okhttp`。QA 的 R8 规则仅保留设备测试使用的两个宿主方法，工厂、记录和拦截逻辑仍参与压缩。

## Release 隔离

从 SDK 根目录运行。将 `$buildTools` 设为本机含 aapt2 的 Build Tools 目录。

```powershell
$report = Join-Path $PWD 'build/custom-okhttp-release-runtime.txt'
.\samples\gradlew.bat -p samples @binary :custom-okhttp-demo:dependencies --configuration releaseRuntimeClasspath --console=plain | Set-Content $report
$apk = Get-Item samples/custom-okhttp-demo/build/outputs/apk/release/*-release-unsigned.apk
.\scripts\Test-DebugKitRelease.ps1 -Apk $apk.FullName -RuntimeClasspath $report -BuildToolsDirectory $buildTools -ForbiddenLiteral DiagnosticApplication
```
