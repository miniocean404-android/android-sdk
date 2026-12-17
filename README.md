# Android SDK

使用 JDK 21 与 Android SDK Platform 37。库的最低 API 级别为 24，Java 和 Kotlin 字节码目标均为 17。Gradle、AGP 和 Kotlin 版本随独立 Wrapper 和版本目录固定。使用 `ANDROID_HOME` 或当前根目录的 `local.properties` 提供 Android SDK 路径。

本仓库从 Mini Tool 独立拆出，[各模块](modules/)和[独立样例](samples/README.md)共用[项目许可](LICENSE)。各模块的资源目录保留第三方声明。迁移前的源码路径与提交见[历史追溯](.context/90-reference/split.md)。

SDK 库统一放在 `modules/` 下。[Gradle 设置](settings.gradle.kts)将目录映射到原有模块名，例如 `modules/player/core/advanced/` 对应 `:player`，`modules/shared/network/` 对应 `:shared:network`。源码接入时，`androidSdkPath` 仍指向仓库根目录。

从本仓库根目录运行 `./gradlew assembleRelease testDebugUnitTest lintRelease ktlintCheck`。Mini Tool 源码联调时将两个仓库放在同一级目录，构建宿主前按宿主 `gradle/android-sdk.commit` 检出对应提交。二进制接入使用下方脚本同时指定 `-Module adaptive,components,qrcode,qrcode-ui,gallery-core,gallery-ui,media-editor-core,media-editor-ui,player,player-ui,fileserver,shizuku,datastore,network`，再从宿主传入 `-PsdkMode=binary`、`-PsdkRepository` 和同一 `-PsdkVersion`。

## 共享服务与工具

所有库使用 `com.miniocean404.sdk` 组名。发布脚本的 `-Module` 参数使用制品名。

| Gradle 模块 | 制品 | 用途 |
| --- | --- | --- |
| `:shared:components` | [components](modules/shared/components/README.md) | Compose 设计系统与 AVBox 控件 |
| `:shared:utils` | [utils](modules/shared/utils/README.md) | 通用函数和类，当前无实现 |
| `:shared:datastore` | [datastore](modules/shared/datastore/README.md) | 偏好设置、主题和最近使用的稳定标识，依赖 components |
| `:shared:network` | [network](modules/shared/network/README.md) | 调试版 OkHttp 请求记录 |
| `:fileserver` | [fileserver](modules/fileserver/README.md) | HTTP 文件服务、会话和访问日志 |
| `:shizuku` | [shizuku](modules/shizuku/README.md) | 授权状态和预注册系统查询 |

## Compose 组件 SDK

[components](modules/shared/components/README.md) 将设计系统和 AVBox 控件放在同一个 AAR 中，坐标为 `com.miniocean404.sdk:components`。

## 窗口适配 SDK

Mini Tool 通过复合构建消费 `com.miniocean404.sdk:adaptive`。窗口与折叠接口、迁移步骤和验证入口见[窗口适配 SDK](modules/adaptive/README.md)。

## 媒体模块

模块按功能放在 `modules/<功能>/core` 和 `modules/<功能>/ui`。选择 UI 会同时引入对应核心。播放器沿用原发布坐标。接入代码见[独立媒体示例](samples/media-demo/src/main/kotlin/com/miniocean404/sdkdemo/media/MediaActivity.kt)。

| 依赖 | 接入方式 |
| --- | --- |
| `qrcode`、`qrcode-ui` | `ScannerScreen` 接收采集源和解码器列表。默认 CameraX 和 ZXing，可切换至 ML Kit 内置模型。自定义采集实现 `ScanCamera`，解码实现 `ScanDecoder`，各方案使用唯一稳定 ID。 |
| `gallery-core`、`gallery-ui` | `GalleryPicker` 返回有序媒体、编辑结果 URI 和归一化裁剪区域。按授权范围查询媒体，预览复用播放器核心。 |
| `media-editor-core`、`media-editor-ui` | 通过选择器的 `editor` 参数接入 `MediaEditor`。导出结果在缓存中，需长期保留时由宿主复制。AI 处理通过 `onAi` 接入。 |

### 切换扫码方案

进入「扫一扫」后点右上角「历史」，在「识别」选择 ZXing 或 ML Kit。相机和相册图片使用同一项设置。历史记录默认包含完整扫码结果，位于应用的私有非备份目录。关闭记录后停止新增，删除单条或清空可移除旧记录。

宿主可向 `ScannerScreen` 传入 `sources` 与 `engines`，在构建时引入各 SDK 的实现，运行中按 ID 切换。每次取景创建独立会话，关闭旧会话时释放相机和解码器。自定义 UI 可直接依赖 `qrcode`，通过 [ScanCamera](modules/qrcode/core/src/main/kotlin/com/miniocean404/sdk/qrcode/ScanCamera.kt) 和 [ScanEngine](modules/qrcode/core/src/main/kotlin/com/miniocean404/sdk/qrcode/ScanEngine.kt) 组装。

### 编辑结果与配乐

原文件保持不变。宿主按 `GallerySelection` 顺序读取结果，优先使用编辑后的 URI。全屏构图区域使用经方向校正的归一化坐标，宿主可将其传给 `exportMedia` 生成副本。实况照片需用 `exportMotionPhoto` 同时处理封面和动态部分。

示例曲目 Carefree 和 Monkeys Spinning Monkeys 来自 [Kevin MacLeod](https://incompetech.com/music/royalty-free/)，采用 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 许可。对外分享混音作品时保留曲名、作者、来源和许可，并注明剪辑或混音。

## 二维码 SDK

[qrcode](modules/qrcode/README.md) 统一提供二维码生成、图片识别与相机扫码。核心位于 `modules/qrcode/core`，可替换的 Compose 界面位于 `modules/qrcode/ui`。

从当前目录验证独立构建：

```powershell
.\gradlew.bat :qrcode:assembleRelease :qrcode:testDebugUnitTest :qrcode:lintRelease :qrcode-ui:assembleRelease :qrcode-ui:testDebugUnitTest :qrcode-ui:lintRelease
```

Mini Tool 通过复合构建使用同一份源码。从 Mini Tool 根目录验证 SDK 和宿主入口：

```powershell
.\gradlew.bat :miniocean404-android-sdk:qrcode:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :feature:qrcode:testDebugUnitTest :app:lintDebug
```

Mini Tool 依次读取 `-PandroidSdkPath`、自身 `local.properties` 中的 `androidSdkPath`、同级仓库 `../android-sdk`。相对路径从 Mini Tool 根目录计算，Windows 属性值可用正斜杠。Mini Tool 通过此路径解析所有 SDK 库。缺少有效 SDK 目录时，宿主在配置阶段报告解析路径和修正入口。

验证配置优先级时，先在临时干净检出用同级仓库运行上面的复合构建任务，再将 `local.properties` 的 `androidSdkPath` 指向另一个候选目录重复运行。可分别将较低优先级的值指向缺失目录，再传入较高优先级的有效值验证覆盖。最后以 `-PandroidSdkPath=./missing-sdk` 和一个存在但没有 settings 的目录分别运行 `help`，核对配置阶段的错误包含解析路径和修正入口。

从候选提交的干净检出发布到本轮专用文件型 Maven 仓库。从当前目录运行：

```powershell
.\scripts\Publish-QrCodeCandidate.ps1 -Repository 'D:/sdk-verification/qrcode-run-01' -Version '0.1.0-rc01'
```

脚本在仓库根写入 `sdk-publication.properties`，记录提交、坐标、AAR、POM 和 Gradle Module Metadata 的路径与 SHA-256。Windows 验收入口见[独立 SDK 样例](samples/README.md)。源码默认开发版本为 `0.1.0-SNAPSHOT`。其他库或同轮的多库制品用 `-Module` 逐项指定，例如：

```powershell
.\scripts\Publish-SdkCandidate.ps1 -Module adaptive,qrcode -Repository 'D:/sdk-verification/adaptive-run-01' -Version '0.1.0-rc02'
```

## 播放器 SDK

新接入可按需选择[内核与界面](modules/player/README.md)。例如只引入 `player-exo` 和 `player-ui-portrait` 即可播放竖屏剧集。五种播放内核切换、经典内嵌播放、竖屏短剧与文件浏览见[示例](samples/playback-demo/src/main/kotlin/com/miniocean404/sdkdemo/playback/PlaybackActivity.kt)。

文件管理可独立接入 [file-browser-ui](modules/file-browser/ui/README.md) 或仅使用 [file-browser-core](modules/file-browser/core/README.md)。两者均不依赖播放器。

### 高级播放器兼容入口

`com.miniocean404.sdk:player` 提供[播放核心](modules/player/core/advanced/README.md)。`com.miniocean404.sdk:player-ui` 提供[播放器界面](modules/player/ui/advanced/README.md)，同时引入播放核心和窗口适配。应用启用 Core Library Desugaring，并使用 `com.android.tools:desugar_jdk_libs_nio:2.1.5`。

SDK 构建和消费构建需提供 Google Maven 和 Maven Central。弹幕库 DanmakuFlameMaster 使用 Maven Central 的 `com.github.ctiao:dfm:0.9.25`。`http://4thline.org/m2` 仅用于 `org.fourthline.cling` 和 `org.seamless`，`https://jitpack.io` 仅用于 `com.github.mcxinyu:LibRtmp-Client-for-Android`。使用 `player-ui` 的应用从打包资源排除 Cling 的 `META-INF/beans.xml`。

在同一次发布中指定播放器候选和窗口适配。从 SDK 根目录执行以下命令。

```powershell
.\gradlew.bat :player:assembleRelease :player:testDebugUnitTest :player-ui:assembleRelease :player-ui:testDebugUnitTest
.\scripts\Publish-SdkCandidate.ps1 -Module adaptive,player,player-ui -Repository 'D:/sdk-verification/player-run-01' -Version '0.1.0-rc03'
```


从 Mini Tool 根目录验证 SDK 测试入口、宿主及其设备测试的编译、受影响的 JVM 测试和 Lint。

```powershell
.\gradlew.bat :miniocean404-android-sdk:player:testDebugUnitTest :miniocean404-android-sdk:player-ui:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :feature:tvbox:testDebugUnitTest :app:lintDebug
```

播放器源码切换前的恢复点是 `d4c1af8`。回退播放器切换时恢复同一次提交中的两个旧模块、宿主依赖和调用，再重跑宿主构建、测试、Lint 和播放验收。需要继续回退窗口适配时，先完成播放器回退，或继续提供与播放器候选兼容的 `adaptive` 制品。[独立播放器样例和制品验证](samples/README.md#播放器独立样例)

## 二维码源码恢复

切换前的宿主恢复点是 `3d0e4fb80469fcf2dd75d862d34eecb2b69f973d`。单独验证旧实现时，在该提交的干净工作树运行宿主构建和宿主 `feature/qrcode/README.md` 中的二维码工具测试。恢复本次切换时，从切换提交恢复二维码库依赖、包引用、模块和构建配置，重新运行宿主构建、测试、Lint 和扫码生成验收。若当前宿主已有其他 SDK 库依赖，继续保留 SDK 复合构建。

## Mini Tool 迁移基线

迁移起点为 `48df39ab8139ffc637cd997f84e770c8c587b022`。构建、单测与 Lint 在该提交的干净检出统一验证，记录原始日志路径和结果：

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

合并前的 RC09（`fec909af`）在本轮范围内通过 40 项验收，另有 3 项实体 DLNA 验收暂缓。合并后未重新全量验收。通用检查见 [DLNA 接收端验证](.context/PITFALLS/dlna-receiver.md)。接收端实播、回连、前后台对照和局域网权限见 Mini Tool 的[实体投屏延期清单](https://github.com/miniocean404-android/android-tool-compose/blob/main/.context/100-todo/06-deferred/player-deferred.md)。
