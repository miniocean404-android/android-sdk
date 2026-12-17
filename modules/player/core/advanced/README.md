# 播放器核心 SDK

依赖 `com.miniocean404.sdk:player:<version>`，Kotlin 包名为 `com.miniocean404.sdk.player`。本库移植自 AVBox，提供播放内核、轨道、字幕、弹幕和系统媒体控制。通过 [第三方声明](src/main/resources/META-INF/miniocean404-sdk/player/THIRD_PARTY_NOTICES.txt) 和 [AGPL-3.0](src/main/resources/META-INF/miniocean404-sdk/player/LICENSE) 可查来源。Anime4K GLSL 文件保留各自的 MIT 许可证和版权。

[播放核心术语](../../../../.context/10-architecture/GLOSSARY.md#播放核心) · [页面交接](../../../../.context/60-features/player.md#页面交接) · [定时关闭](../../../../.context/60-features/player.md#定时关闭)

## 接入

宿主在主线程的 `Application.onCreate()` 调用 `PlayerSdk.initializePlayback(application, config)`，传入偏好后端、按需提供缓存目录的函数、宿主创建的通知点击 `PendingIntent` 和 `PlaybackNotification`。通知配置包括渠道 ID、名称、描述、重要程度、专用的正整数通知 ID 和有效小图标。同一个 Application 重复传入相同配置无副作用。配置无效抛出 `IllegalArgumentException`，从非主线程绑定或重复传入不同配置抛出 `IllegalStateException`。缓存、网络和解码器首次使用时创建。

`PlayerSdk.initialize(context, config)` 可绑定 HTTP 客户端、日志、文字和宿主扩展。通过 `PlayerGateways` 安装播放源、进度及弹幕接口。

首版保留的调用入口如下。

- `PlayerSdk`、`PlayerEnv`、`PlayerGateways`、`SharedPreferencesPlayerKv` 及其配置和宿主接口，负责播放环境、宿主数据和持久化。
- `PlayerSdk.engine(context)`、`PlaybackService.engine(context)`、`PlaybackEngine`、`PlaybackHostApi`、`PageHost`、`PlaybackPage`、`PlaybackSession` 与 `PlaybackViewBridge`，负责共享播放、页面交接和播放状态。
- `MyVideoView`、`AppPlayerView`、`KernelPlayer`、`ExoPlayer` 和 `engine.PlayerEngine`，提供视图接入、内核控制和 Media3 事件。独立前台播放也可直接构造 `PlayerEngine`，调用 `setDataSource`、`prepare`、`start` 和 `release`。
- `model`、`port` 和 `state` 中被上述调用面引用的模型与接口，以及播放器界面调用到的轨道、编解码信息、画面效果、缓存、偏好和播放工具。

API 26 起，受支持的手机提供后台媒体服务。API 31 起，首次后台服务启动需要可见 Activity。正在运行的媒体会话可以继续响应通知和蓝牙媒体键。进程死亡后，收到旧通知动作或媒体键时没有会话就安全结束。

本库声明网络、唤醒锁、媒体播放前台服务及通知权限。投屏、语音和分享归相应界面或宿主负责。Mini Tool 的宿主继续使用偏好文件 `avbox_player`、原播放进度键、`exo-video-cache` 缓存目录、通知渠道 `music_playback` 和通知 ID `1001`。

Android 消费项目启用 Core Library Desugaring，并添加 `com.android.tools:desugar_jdk_libs_nio:2.1.5`。公开签名使用 Media3、OkHttp、协程和 DanmakuFlameMaster。SDK 自有 Android 资源全部使用 `sdk_player_` 前缀，当前模块没有需保留固定名称的 Media3 资源覆盖。

Media3 保留 RTMP 数据源，运行时由 `com.github.mcxinyu:LibRtmp-Client-for-Android:v3.2.0.m2` 提供 JNI 实现。该制品对应提交 `f0f713a1c88f72f62f177d035c38cc88a27be8c5`，四种 ABI 的 `librtmp-jni.so` ELF 加载段均按 16 KB 对齐。AAR 的 SHA-256 为 `8fa44f51f823a73807a73fa06495bb0b7d624b0c2aea60675ff37df704b4b7cc`。客户端和所含 librtmp 的许可随 SDK 打包。 [RTMP 来源与许可](src/main/resources/META-INF/miniocean404-sdk/player/THIRD_PARTY_NOTICES.txt)

## 验证

从 SDK 根目录执行本地构建、已有 JVM 测试和 Lint。JVM 测试由 JUnit Platform 的 Vintage 引擎发现，基线共有 15 个 `@Test` 方法。设备套件另有 5 个 `@Test` 方法，包含多音轨播放、媒体控制、DNS、偏好存储及其他实机行为，实际执行数按设备 API 与假设条件记录。

```powershell
.\gradlew.bat :player:assembleRelease :player:testDebugUnitTest :player:lintRelease
.\gradlew.bat :player:connectedDebugAndroidTest
```

编译与运行组合、R8、API 24、各 ABI 的实际 FFmpeg 解码器及 16 KB 环境结果由独立候选验收记录。JNI 文件打包只证明 ABI 被制品包含。
