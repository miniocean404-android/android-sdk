# ASM 抓包验收样例

从 SDK 根目录执行。只有设置 `-PdebugKitAsm=true` 才加载本样例和插件。

```powershell
.\gradlew.bat -p samples :asm-okhttp-demo:connectedDebugAndroidTest -PdebugKitAsm=true -PsdkMode=source
.\gradlew.bat -p samples :asm-okhttp-demo:connectedQaAndroidTest -PdebugKitAsm=true -PdebugKitTestBuildType=qa -PsdkMode=source
```

设备测试访问本机回环服务，分别检查独立、显式、派生和排除工厂的抓包数为 1、1、1、0。QA 启用 R8。Release 保留相同的普通 OkHttp 工厂并关闭压缩，可通过 `:asm-okhttp-demo:assembleRelease` 和 `:asm-okhttp-demo:dependencies --configuration releaseRuntimeClasspath` 检查 DEX 与依赖。

制品模式先将 SDK 运行时、插件标记和实现 JAR 发布至同一 Maven 仓库。运行这里的命令时改用 `-PsdkMode=binary -PsdkRepository=<仓库绝对路径> -PsdkVersion=<已发布版本>`。发布命令见[插件说明](../../modules/debug-kit/gradle-plugin/README.md)。
