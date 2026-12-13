# adaptive 1.0.0 旧版交付

旧项目可继续使用 `com.minitool:adaptive:1.0.0` 和 `com.minitool.adaptive.*`。将[原始 Maven ZIP](adaptive-sdk-1.0.0.zip)解压到项目的 `local-sdk/`，让其下直接包含 `com/`。在 [settings.gradle.kts](settings.gradle.kts) 的示例中，该坐标从这个文件型仓库解析，第三方依赖从 Google Maven 和 Maven Central 解析。旧 AAR 的最低 API 为 24，编译至少需要 API 37，宿主可关闭核心库脱糖。

## 归档依据

- ZIP 原件来自 Mini Tool 本地的 `core/adaptive/build/outputs/adaptive-sdk-1.0.0.zip`，Maven 元数据记录的更新时间为 2026-11-30 16:42:40 UTC。归档保留原始字节，包括 AAR、源码 JAR、POM、Gradle Module Metadata 和各文件校验和。ZIP 的 SHA-256 见[校验和](adaptive-sdk-1.0.0.zip.sha256)。
- 源码 JAR 的四个 Kotlin 文件与 Mini Tool 提交 `4fc653ef1ba81d47e2c26d0c8e674c6082aa8a7e` 的对应源码一致。该提交提供源码追溯锚点，原件的实际构建提交待验证。
- 原 ZIP 同目录存在历史文件 `adaptive-consumer-1.0.0-release.apk`。其清单记录包名 `external.adaptive.consumer`、版本 `1.0.0`、最低 API 24。该包名是本地消费验证的线索，不能据此判断有其他使用方。

2026-12-13，维护者确认使用范围仅限 Mini Tool，无其他项目的兼容要求。当前宿主已切换到 `com.miniocean404.sdk:adaptive`。保留旧坐标、包名、原 ZIP 和校验和供历史构建复现。

## 独立宿主验收

将本目录复制到 Mini Tool 之外。在复制后的目录运行下列命令。准备 JDK 21、Android SDK Platform 37，并通过 `ANDROID_HOME` 或本目录的 `local.properties` 指定 Android SDK。以下用法需要 Gradle 9.8.2。也可将最后一行中的 `gradle` 换成 SDK 的 Wrapper，例如 `& 'D:/checkout/android-sdk/gradlew.bat'`。

```powershell
$zip = 'adaptive-sdk-1.0.0.zip'
$expected = (Get-Content -LiteralPath "$zip.sha256").Split()[0]
if ((Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash -ne $expected) {
    throw "ZIP 校验失败，请重新取得 $zip。"
}
Expand-Archive -LiteralPath $zip -DestinationPath local-sdk -ErrorAction Stop
gradle --project-dir . verifyLegacyBinary assembleRelease lintRelease
```

验收任务检查 Release 编译与运行配置均解析到 `com.minitool:adaptive:1.0.0` Maven 模块。Release 使用调试签名供设备验收，启用 R8，核心库脱糖关闭，Lint 将 `NewApi` 视为错误。

在 API 24 设备与支持折叠姿态的设备上分别安装 Release APK。将 `<serial>` 换成目标设备的 ADB 序列号。

```powershell
adb -s '<serial>' shell getprop ro.build.version.sdk
adb -s '<serial>' install -r 'build/outputs/apk/release/adaptive-legacy-consumer-release.apk'
adb -s '<serial>' shell am start -n 'com.miniocean404.sdkdemo.adaptivelegacy/.LegacyAdaptiveActivity'
```

1. 在 API 24 上启动，检查整窗宽高、宽高等级和蓝色内容区均可见。通过旋转或调整分屏宽度改变窗口空间，核对尺寸更新和断点切换。宽度断点为 600、840 dp，高度断点为 480、900 dp。
2. 在折叠设备上改变姿态，核对折叠特征的数量、方向和位置会更新，分隔折线或完全遮挡的铰链出现时蓝色内容区留在最大的连续区域内。
3. 记录设备型号、系统 API、使用的窗口尺寸与折叠姿态，保存两类场景的屏幕证据，以及 Maven 解析、构建与 Lint 日志。上述构建和设备验收待统一执行。
