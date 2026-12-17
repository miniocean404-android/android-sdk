# SDK 独立消费样例

## 扫码、相册和媒体编辑

从本目录运行 `.\gradlew.bat :media-demo:assembleDebug :media-demo:assembleDebugAndroidTest`。安装后在「扫一扫」的历史页切换识别方案，在「相册与编辑」中预览图片或视频并进入编辑。示例通过编辑回调组合模块，宿主可以只使用选择器。扫码历史包含敏感内容，测试请用示例二维码，结束后清除历史。

在测试设备上运行 `.\gradlew.bat :media-demo:connectedDebugAndroidTest`。用例需要相机和媒体读取权限，使用同一张双码图片验证两种识别方案。

使用 JDK 21 与 Android SDK Platform 37。用 `ANDROID_HOME` 或样例根目录的 `local.properties` 提供 Android SDK。Lint 将 `NewApi` 作为错误，Release 构建启用 R8 并使用调试签名。二维码和窗口适配样例关闭脱糖，播放器样例使用 `desugar_jdk_libs_nio:2.1.5`。

## 源码模式

从 `android-sdk/samples` 运行。样例默认使用上一级目录（`..`）的 SDK 源码。需要时用 `-PandroidSdkPath=<SDK 根目录>` 指定其他 SDK。

```powershell
.\gradlew.bat :qrcode-demo:assembleRelease :qrcode-demo:lintRelease
```

## 二进制模式

将整个 `android-sdk/samples` 复制到 Mini Tool 目录外。从复制后的根目录运行下列命令，换成候选检出、本轮 SDK 版本和 Maven 仓库。用已选候选检出的 `git rev-parse HEAD` 提供 `sdkSourceCommit`，验收任务会将它与发布清单独立比对。每种模式使用一个新建的 Gradle 用户目录。

```powershell
$sourceCommit = git -C 'D:/path/to/candidate-checkout' rev-parse HEAD
if ($LASTEXITCODE -ne 0) { throw '无法读取验收预期的候选提交' }

function Invoke-SdkBinaryCheck([string] $Cache, [string] $Metadata, [string[]] $Candidate, [string[]] $Tasks) {
    $log = "sdk-$Metadata-resolution.log"
    .\gradlew.bat -g $Cache @Candidate "-PsdkMetadata=$Metadata" --debug --console=plain @Tasks 2>&1 |
        Tee-Object -FilePath $log |
        Select-String 'Loading file:.*[/]com[/]miniocean404[/]sdk[/].*\.(module|pom)\s*$|BUILD (SUCCESSFUL|FAILED)'
    if ($LASTEXITCODE -ne 0) { throw "SDK 二进制验收失败，请检查 $log" }
}

$candidate = @('-PsdkMode=binary', '-PsdkVersion=0.1.0-rc01', '-PsdkRepository=D:/sdk-verification/qrcode-run-01', "-PsdkSourceCommit=$sourceCommit")
$checks = @(':qrcode-demo:verifySdkBinary', ':qrcode-demo:assembleRelease', ':qrcode-demo:lintRelease')
Invoke-SdkBinaryCheck 'D:/sdk-verification/cache-gradle' gradle $candidate $checks
Invoke-SdkBinaryCheck 'D:/sdk-verification/cache-pom' pom $candidate $checks
```

二进制设置关闭源码复合构建，将 SDK 组绑定到指定文件仓库。标准模式只启用 Gradle Module Metadata。纯 POM 模式只启用 POM 并关闭 Gradle 元数据重定向。验收任务检查 Release 编译与运行配置的组件类型、选定变体、传递依赖以及解析到的原始 AAR 和候选仓库元数据的 SHA-256。报告位于各样例的 `build/reports/sdk-binary/`。在各模式的 `sdk-<模式>-resolution.log` 中核对每个 SDK 坐标的 `Loading file:` 记录，确保路径与报告中的 `.module` 或 POM 一致。同一坐标能成功解析为 Maven 模块，且该文件是候选仓库唯一启用的元数据来源时，即可确认本轮读取的文件。每轮归档匹配的解析日志、报告、生产清单和 APK，运行第二轮前先归档第一轮 APK。

只连接本轮 API 24 验收设备，用 `adb shell getprop ro.build.version.sdk` 确认返回 `24`，再用启用 R8 的 Release 运行二维码生成和识别：

```powershell
.\gradlew.bat -g D:/sdk-verification/cache-pom @candidate -PsdkMetadata=pom :qrcode-demo:connectedReleaseAndroidTest
```

用例通过按钮生成含中文和网址的二维码，核对 ARGB 识别和亮度识别结果。设备报告位于 `qrcode-demo/build/reports/androidTests/connected/`。验收记录包含设备 API、Gradle、AGP、Kotlin、JDK、宿主 compileSdk，以及 AAR 元数据中的 minCompileSdk。一次通过只证明本轮使用的工具链组合。

## 窗口适配样例

独立样例用 `com.miniocean404.sdk:adaptive` 读取当前窗口尺寸、局部安全区和折叠几何。使用相同的 JDK、Android SDK 和禁用脱糖的 Release 配置。

从候选提交的干净检出进入 `android-sdk` 发布：

```powershell
.\scripts\Publish-SdkCandidate.ps1 -Module adaptive -Repository 'D:/sdk-verification/adaptive-run-01' -Version '0.1.0-rc02'
```

从 `android-sdk/samples` 根目录验证源码消费，然后把该样例工程复制到 Mini Tool 目录之外，用隔离的 Gradle 用户目录分别验证两种二进制元数据：

```powershell
.\gradlew.bat :adaptive-demo:assembleRelease :adaptive-demo:assembleReleaseAndroidTest :adaptive-demo:lintRelease

$adaptive = @('-PsdkMode=binary', '-PsdkVersion=0.1.0-rc02', '-PsdkRepository=D:/sdk-verification/adaptive-run-01', "-PsdkSourceCommit=$sourceCommit")
$checks = @(':adaptive-demo:verifySdkBinary', ':adaptive-demo:assembleRelease', ':adaptive-demo:assembleReleaseAndroidTest', ':adaptive-demo:lintRelease')
Invoke-SdkBinaryCheck 'D:/sdk-verification/adaptive-cache-gradle' gradle $adaptive $checks
Invoke-SdkBinaryCheck 'D:/sdk-verification/adaptive-cache-pom' pom $adaptive $checks
```

每种元数据模式都比对 `adaptive-demo/build/reports/sdk-binary/` 与生产清单中的提交、AAR、元数据和 SHA-256，并归档 Release APK。记录 Gradle、AGP、Kotlin、Compose 编译器、Compose BOM、JDK 和 AAR `minCompileSdk`；样例版本只能说明本轮实际运行过的消费组合。

只连接本轮 API 24 手机或手机模拟器，先用 `adb shell getprop ro.build.version.sdk` 确认返回 `24`，再运行 R8 Release 设备测试：

```powershell
.\gradlew.bat -g D:/sdk-verification/adaptive-cache-pom @adaptive -PsdkMetadata=pom :adaptive-demo:connectedReleaseAndroidTest
```

设备测试按稳定 ID 读取整窗 `adaptive_demo_window_size` 和局部 `adaptive_demo_pane_size`，通过系统旋转改变窗口，检查两项读数更新且 `adaptive_demo_selection` 保持选中。

在支持折叠姿态的设备上安装并打开同轮 Release APK。将 `<serial>` 换成设备的 ADB 序列号：

```powershell
adb -s '<serial>' install -r 'adaptive-demo/build/outputs/apk/release/adaptive-demo-release.apk'
adb -s '<serial>' shell am start -n 'com.miniocean404.sdkdemo.adaptive/.AdaptiveDemoActivity'
```

1. 展平窗口并选中 `adaptive_demo_selection`。记录 `adaptive_demo_pane` 的边界和 `adaptive_demo_hinge_count`。
2. 切换到书本或桌面姿态。检查 `adaptive_demo_hinge_count` 和 `adaptive_demo_hinge_0` 所示的特征方向、边界，确认蓝色内容区只占最大的连续区域，并保留选中状态。
3. 恢复展平。核对铰链读数和内容区回到与当前姿态相符的状态。保存每个步骤的截图、设备型号和 API。需要界面树时，可用 `adb shell uiautomator dump /sdcard/adaptive-demo.xml` 记录相同 ID 和边界。

## 播放器独立样例

| 样例 | 直接 SDK 坐标 | Release 应用 ID | 验收入口 |
| --- | --- | --- | --- |
| `player-demo` | `com.miniocean404.sdk:player` | `com.miniocean404.sdkdemo.player` | 从生产 `PlayerEngine` 播放包内 ALAC，显示实际解码器和播放位置。设备测试查播放进度、解码器和安装包权限。 |
| `player-ui-demo` | `com.miniocean404.sdk:player-ui` | `com.miniocean404.sdkdemo.playerui.sharecheck` | 用独立色板和宿主片库播放视频、音乐，验证 XML 控件、字幕、弹幕、内嵌、全屏、小窗及分享。设备测试从视频切入音乐，验证两种播放时钟实际推进。 |

界面样例的 Release 运行配置通过 `player-ui` 传递得到 `player` 和 `adaptive`。编译配置可访问 `player` 的公开接口。样例从 Maven Central 解析弹幕库 `com.github.ctiao:dfm:0.9.25`，将 RTMP 客户端精确绑定到 JitPack，将 Cling 和 Seamless 绑定到提供旧制品的 4thline 仓库。样例的 Release APK 和设备测试 APK 排除 Cling 的 `META-INF/beans.xml`。界面样例的宿主网络配置允许与运行时发现的 HTTP 接收端通信，HTTPS 沿用系统信任策略。

### 构建与制品来源

在候选提交的干净检出中，从 `android-sdk` 发布固定版本至外部空仓库。源码样例从 `android-sdk/samples` 执行，默认使用同一检出的 SDK。构建产物包含 Release APK、设备测试 APK、R8 mapping 和 Lint 报告。

```powershell
# android-sdk
.\scripts\Publish-SdkCandidate.ps1 -Module qrcode,adaptive,player,player-ui -Repository 'D:/sdk-verification/player-run-01/maven' -Version '0.1.0-rc03'

# SDK 源码验收。从 android-sdk/samples 执行。
.\gradlew.bat :player-demo:assembleRelease :player-demo:assembleReleaseAndroidTest :player-demo:lintRelease :player-ui-demo:assembleRelease :player-ui-demo:assembleReleaseAndroidTest :player-ui-demo:lintRelease
```

把整个 `android-sdk/samples` 复制到 Mini Tool 目录外的空目录。为两轮各使用一个新的 Gradle 用户目录，并分别保留生成的 APK、测试 APK、mapping、Lint、`build/reports/sdk-binary/<模式>.txt` 和仓库中的 `sdk-publication.properties`。归档第一轮产物后再运行第二轮，以保留各轮对应的 APK。

```powershell
$run = 'D:/sdk-verification/player-run-01'
$candidate = @('-PsdkMode=binary', '-PsdkVersion=0.1.0-rc03', "-PsdkRepository=$run/maven", "-PsdkSourceCommit=$sourceCommit")
$checks = @(':player-demo:verifySdkBinary', ':player-demo:assembleRelease', ':player-demo:assembleReleaseAndroidTest', ':player-demo:lintRelease',
    ':player-ui-demo:verifySdkBinary', ':player-ui-demo:assembleRelease', ':player-ui-demo:assembleReleaseAndroidTest', ':player-ui-demo:lintRelease')
Invoke-SdkBinaryCheck "$run/gradle-cache" gradle $candidate $checks
Invoke-SdkBinaryCheck "$run/pom-cache" pom $candidate $checks
```

在各轮证据中核对候选完整提交 SHA，确认两个样例各只有一个直接 SDK 依赖，且两张 Release 依赖图的 SDK 模块集合与预期一致。检查每个 SDK 项均为 Maven 模块组件，校验解析到的 AAR 和所选元数据的 SHA-256。记录 Wrapper Gradle 9.8.2、AGP 9.5.0-alpha03、Kotlin 及 Compose 编译器 2.4.21、实际 JDK 21 版本、Compose BOM 2026.09.00、宿主 compileSdk 37、候选的实际 AAR `minCompileSdk` 和 NIO 脱糖版本。以 API 24 的 R8 Release 实测建立本轮工具链基线。

### APK、ABI 和原生解码

分别对两轮的最终 APK 执行 SDK 的 APK 检查脚本。将 `$sdk` 换成候选 SDK 目录，`$ndk` 换成已安装的 NDK 目录。每轮保存脚本输出、退出码和检查的 APK SHA-256。

```powershell
$buildTools = Join-Path $env:ANDROID_HOME 'build-tools/37.0.0'
$readElf = Join-Path $ndk 'toolchains/llvm/prebuilt/windows-x86_64/bin'
$expectedAbis = @('armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64')
& "$sdk/scripts/Test-SdkApk.ps1" -Apk 'player-demo/build/outputs/apk/release/player-demo-release.apk' -BuildToolsDirectory $buildTools -ReadElfDirectory $readElf -Mode player -ExpectedAbis $expectedAbis
& "$sdk/scripts/Test-SdkApk.ps1" -Apk 'player-ui-demo/build/outputs/apk/release/player-ui-demo-release.apk' -BuildToolsDirectory $buildTools -ReadElfDirectory $readElf -Mode player-ui -ExpectedAbis $expectedAbis -ExpectedShareAuthority 'com.miniocean404.sdkdemo.playerui.sharecheck.demo.exports'
```

保留来自最终 APK 的 Manifest。仅核心的应用需保留 `mediaPlayback` 服务且关闭导出，检查投屏服务和权限、语音权限和查询、播放器分享 Provider 均不存在。界面样例的最终 Manifest 中，`com.miniocean404.sdkdemo.playerui.sharecheck.demo.exports` 必须唯一，使用 `PlayerDemoFileProvider`、关闭导出、允许 URI 授权，并指向 `@xml/player_demo_export_paths`。

用 API 24 设备串行执行两轮的 R8 Release 设备测试。以下是纯 POM 轮的命令，Gradle 元数据轮对应使用 `gradle-cache` 和 `-PsdkMetadata=gradle`。每次仅连接当前验收设备。保留测试报告、设备型号、API、进程 ABI、媒体和实际解码器名称。

```powershell
adb shell getprop ro.build.version.sdk
adb shell getprop ro.product.cpu.abilist
.\gradlew.bat -g "$run/pom-cache" @candidate -PsdkMetadata=pom :player-demo:connectedReleaseAndroidTest
adb shell dumpsys package com.miniocean404.sdkdemo.player | Select-String 'primaryCpuAbi'
adb logcat -d -s 'PlayerDemo:I' 'PlayerDemoTest:I' 'ExoPlayer:D'
.\gradlew.bat -g "$run/pom-cache" @candidate -PsdkMetadata=pom :player-ui-demo:connectedReleaseAndroidTest
```

对候选 FFmpeg AAR 中的 `armeabi-v7a`、`arm64-v8a`、`x86`、`x86_64` 逐项运行核心设备测试，确保实际应用进程使用对应 ABI。仅列出设备支持的 ABI 不能证明该 ABI 已执行。ALAC 没有平台通用解码器保证，样例以 Media3 `AnalyticsListener.onAudioDecoderInitialized` 回调的实际名称和播放位置连续推进超过一秒作为门禁。测试要求名称以 `ffmpeg` 开头。若某设备选中平台 ALAC 解码器，该结果记为未覆盖 FFmpeg，并另用实际选中扩展解码器的对应 ABI 设备复验。

对适用 16 KB 的目标 ABI，核对 APK ZIP 对齐和 APK 内全部原生库的 `LOAD` 段 ELF 对齐。实机或可代表该 ABI 的模拟器须关闭 16 KB 应用兼容模式，用 `adb shell getconf PAGE_SIZE` 确认返回 `16384`，再运行 ALAC 测试和界面播放、字幕、弹幕、分享流程。记录设备的兼容模式状态、进程 ABI、页大小、实际解码器和冷启动。缺对应设备或系统镜像的 ABI 单独记为待验。

### 界面、生命周期和分享

在同一版 Release 上从测试图开始操作，记录两个样例的 APK SHA-256。不同系统限制按规格矩阵记录。

1. 视频开始后点「样例字幕」，定位到 7–9 秒或 11–13 秒观察样例字幕。另点「内嵌字幕」选第二段视频，在播放器的轨道面板切换内嵌字幕。通过字幕面板的本地入口和系统文件选择器再读同一 SRT。
2. 在测试图视频点「样例弹幕」。观察 4 秒滚动、7.5 秒顶部和 8.25 秒底部样式。使用播放器弹幕入口切换模式，核对已载入源和进度。录制播放画面并留对应时间。
3. 对同一视频切换内嵌和全屏，旋转设备并返回，核对播放位置、SurfaceView 遮罩、字幕位置和面板层级。系统支持时使用「系统小窗」，核对缩小和展开后仍播放同一视频。在支持预测性返回的系统上记录面板、全屏与音乐页的返回。API 24 核对前台播放，API 26 以上按设备能力测试小窗。
4. 在音乐页播放本地音轨，检查队列、切歌、进度和独立主题。对受支持的 API 26+ 手机核对后台播放、通知点击返回、媒体键、进程冷唤醒和 API 33+ 拒绝通知权限。TV 和 API 24–25 的后台限制另记。
5. 从播放器将已播放的本地视频和截图分享到另一个可打开 `ACTION_SEND` 附件的应用。在接收端打开媒体，分别记录 URI 的 `video`、`image` 别名及对应的解码画面。返回播放器核对内容未丢失。界面样例把本地投屏发布参数设为 `null`，由 Mini Tool 的实体接收端流程验证本地投屏及回收。

### 样例素材

界面样例从 Mini Tool 的 `app/src/androidTest/assets` 按字节复制测试图视频、内嵌字幕测试片、两条音轨、`baseline-cues.srt` 和 `player-danmu-render.xml`，随源文件保留原有内容和许可。弹幕文件是播放渲染用的合成测试句。ALAC 由 440 Hz 正弦波合成，FFprobe 已确认编码标识和 MP4 采样项均为 `alac`，单声道 44.1 kHz，长 24 秒。

```powershell
ffmpeg -f lavfi -i 'sine=frequency=440:sample_rate=44100:duration=24' -c:a alac -map_metadata -1 -fflags +bitexact -flags:a +bitexact 'player-demo/src/main/assets/player-demo-alac.m4a'
ffprobe -v error -show_entries 'stream=codec_name,codec_tag_string,sample_rate,channels:format=duration,size' -of compact 'player-demo/src/main/assets/player-demo-alac.m4a'
```

签入的 ALAC SHA-256 为 `b41fcb2d99b640cc182595bf716255c8b69625bbe02b8e7187e00f42661b3da6`。重建时记录 FFmpeg 版本和新素材的 SHA-256。以上 Gradle、APK、真机和系统门禁待统一验收。

## 播放内核切换与文件浏览

在 samples 目录运行 `./gradlew :playback-demo:assembleDebug :playback-demo:connectedDebugAndroidTest`。示例包含 Exo、IJK、MPV、VLC 和系统 MediaPlayer，按 CPU 架构生成独立 APK，支持两种播放界面，使用现有本地测试片验证播放，也可以通过系统选择器选择多集视频。在竖屏页点右上更多切换内核或进入经典播放器。经典播放器支持内嵌和全屏。文件浏览器独立从首页进入。见[按需依赖](../modules/player/README.md)。
