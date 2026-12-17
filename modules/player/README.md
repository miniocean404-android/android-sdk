# 播放器按需接入

所有模块使用同一版本，坐标前缀为 `com.miniocean404.sdk`。选择一个或多个内核和界面。自绘界面时只需选择内核。

| 组件 | Maven 构件 | 依赖范围 |
| --- | --- | --- |
| [控制器和内核契约](core/common/README.md) | player-api | 不依赖 Compose 或具体解码器 |
| [Media3 ExoPlayer](core/exo/README.md) | player-exo | player-api、Media3，支持 HLS 和 DASH |
| [IJK](core/ijk/README.md) | player-ijk | player-api、IJK Java 与原生库 |
| [MPV](core/mpv/README.md) | player-mpv | player-api、libmpv 及 FFmpeg 原生库 |
| [VLC](core/vlc/README.md) | player-vlc | player-api、VideoLAN libVLC |
| [系统 MediaPlayer](core/system/README.md) | player-system | player-api，使用设备自带的媒体框架 |
| [公共画布与控制](ui/common/src/main/kotlin/com/miniocean404/sdk/player/ui/common/PlayerControls.kt) | player-ui-common | player-api、Compose |
| [经典内嵌与全屏](ui/classic/src/main/kotlin/com/miniocean404/sdk/player/ui/classic/ClassicPlayer.kt) | player-ui-classic | 公共界面、adaptive |
| [竖屏短剧](ui/portrait/src/main/kotlin/com/miniocean404/sdk/player/ui/portrait/PortraitPlayer.kt) | player-ui-portrait | 公共界面、adaptive、图片加载 |

只使用 Exo 和竖屏 UI 的宿主可这样声明依赖。

```kotlin
dependencies {
    implementation("com.miniocean404.sdk:player-exo:$sdkVersion")
    implementation("com.miniocean404.sdk:player-ui-portrait:$sdkVersion")
}
```

在 SDK 源码构建中，使用 `project(":player-exo")` 等项目依赖。使用本地 Maven 时，发布所选组件和传递依赖。例如从干净检出执行以下命令。

```powershell
.\scripts\Publish-SdkCandidate.ps1 -Module adaptive,player-api,player-exo,player-ui-common,player-ui-portrait -Repository 'D:/sdk-verification/portrait-01/maven' -Version '0.1.0-rc01'
```

## 多内核打包

运行时菜单由注册的工厂生成。只注册一个工厂时隐藏内核选项。要减少 APK 体积，应同时省略不用的 Gradle 依赖。系统内核只需声明 `player-system` 并注册 `SystemPlayerFactory`，可与任一轻量界面搭配。

MPV 和 VLC 各自提供 C++ 运行库。两个包同时接入时，按[示例应用](../../samples/playback-demo/build.gradle.kts)先声明 MPV，再声明 VLC，在应用模块配置 `android.packaging.jniLibs.pickFirsts.add("lib/*/libc++_shared.so")`。当前 MPV 需要 VLC 所带版本未提供的符号，升级或调整依赖顺序后要核对 APK 内的库并复验播放。单独接入任一个包时无需此规则。

## 切换与生命周期

- 每个会话持有一个 `PlayerController`，只注册宿主实际打包的工厂。第一项是默认内核。需要更多内核时实现 `PlayerEngineFactory` 和 `PlayerEngine`，为每种实现分配唯一 ID。
- 运行中调用 `switchEngine` 会释放旧内核并用原片源、位置、倍速和播放意图重新准备。切换会有加载时间，定位精度取决于关键帧和内核。运行时只可使用已打包的实现。
- 在宿主中用同一控制器切换 `PortraitPlayer` 和 `ClassicPlayer`。切换时不要重新 `open`。只有单一界面时不提供切换入口。选集、播完续集、社交数据和分享由宿主负责。播放页离开前台时暂停，会话结束时释放控制器。
- [示例源码](../../samples/playback-demo/src/main/kotlin/com/miniocean404/sdkdemo/playback/PlaybackActivity.kt)展示五种内核、双界面、授权本地文件和后台暂停。示例 Activity 处理旋转与窗口变化。若宿主会重建 Activity，应在保留的会话中管理控制器。
- 原有 [player](core/advanced/README.md) 与 [player-ui](ui/advanced/README.md) 继续提供字幕、弹幕、后台媒体会话、投屏等高级功能，仍使用原 Media3 栈。它们不属于上表的轻量组合。
