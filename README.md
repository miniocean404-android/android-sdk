# Android SDK

使用 JDK 21 与 Android SDK Platform 37。库的最低 API 级别为 24，Java 和 Kotlin 字节码目标均为 17。Gradle、AGP 和 Kotlin 版本随独立 Wrapper 和版本目录固定。使用 `ANDROID_HOME` 或当前根目录的 `local.properties` 提供 Android SDK 路径。

## 二维码候选

从当前目录验证独立构建：

```powershell
.\gradlew.bat :qrcode:assembleRelease :qrcode:testDebugUnitTest :qrcode:lintRelease
```

从 Mini Tool 根目录验证宿主 Wrapper 可联调同一候选：

```powershell
.\gradlew.bat :miniocean404-android-sdk:qrcode:testDebugUnitTest
```

Mini Tool 依次读取 `-PandroidSdkPath`、自身 `local.properties` 中的 `androidSdkPath`、`./android-sdk`。相对路径从 Mini Tool 根目录计算，Windows 属性值可用正斜杠。阶段 0 的宿主独立运行条件是没有显式指定 SDK 路径、仓库内 SDK 目录缺失、宿主仍使用旧二维码模块。在宿主开始使用 SDK 坐标的切换提交，将根 settings 的 `androidSdkRequired` 改为 `true`。

验证配置优先级时，先在临时干净检出用内置目录运行上面的复合构建任务，再将 `local.properties` 的 `androidSdkPath` 指向另一个候选目录重复运行。可分别将较低优先级的值指向缺失目录，再传入较高优先级的有效值验证覆盖。最后以 `-PandroidSdkPath=./missing-sdk` 和一个存在但没有 settings 的目录分别运行 `help`，核对配置阶段的错误包含解析路径和修正入口。

从候选提交的干净检出发布到本轮专用文件型 Maven 仓库。从当前目录运行：

```powershell
.\scripts\Publish-QrCodeCandidate.ps1 -Repository 'D:/sdk-verification/qrcode-run-01' -Version '0.1.0-rc01'
```

脚本在仓库根写入 `sdk-publication.properties`，记录提交、坐标、AAR、POM 和 Gradle Module Metadata 的路径与 SHA-256。Windows 验收入口见[独立 SDK 样例](../sdk-demo/README.md)。源码默认开发版本为 `0.1.0-SNAPSHOT`。

## Mini Tool 迁移基线

迁移起点为 `48df39ab8139ffc637cd997f84e770c8c587b022`。构建、单测与 Lint 在该提交的干净检出统一验证，记录原始日志路径和结果：

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

后台播放、系统媒体控制及实体接收端投屏待在该提交复验。以[播放核心的设备测试](../core/player/README.md#验证)和迁移规格的设备路径为入口，分别保存后台播放、远程拖动 Range 及退后台的设备证据。已有历史记录保存在 `.scratch/player-controls-parity/evidence/08-12/audit/runs.md`，历史结果对应各自记录的 APK 和提交。
