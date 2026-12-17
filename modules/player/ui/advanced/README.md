# 播放器界面（`com.miniocean404.sdk:player-ui`）

`PlayContainer` 把 `MyVideoView` 与 Compose 播放控件放进同一个 Android View，提供手势、选轨、字幕、弹幕和 DLNA 投屏。音乐页使用 `PlayContainer.Mode.AUDIO` 播放，由 `MusicPlayerScreen` 显示队列和歌词。

[控制层与面板](../../../../.context/60-features/player.md#控制层与面板) · [手势与播放模式](../../../../.context/60-features/player.md#手势与播放模式) · [DLNA 接收端验证](../../../../.context/PITFALLS/dlna-receiver.md)

## 宿主接入

在应用中声明 `implementation("com.miniocean404.sdk:player-ui:0.1.0-SNAPSHOT")`。它通过公开依赖提供 `player` 类型，运行时带入 `adaptive` 和用于 DLNA 的 Cling。宿主须开启核心库脱糖并声明 `com.android.tools:desugar_jdk_libs_nio:2.1.5`。Cling JAR 声明了 CDI 容器，宿主 APK 用 `android.packaging.resources.excludes.add("META-INF/beans.xml")` 排除对应条目。[模块依赖](build.gradle.kts)

应用初始化时先绑定播放核心的网关和 `PlayerAppEnvHolder.impl`，后者可使用 `DefaultPlayerAppEnv`。视频页在 Compose 的 `AndroidView` 中创建 `PlayContainer(activity, viewContext)`，将 `pageHostRef` 设为页面的 `PageHost`，再调用 `setData` 传入 `PlaybackSession`。在 `ON_START` 调用 `hostResume()`，在 `ON_STOP` 保存进度并调用 `hostPause()`，在 `AndroidView.onRelease` 调用 `hostDestroy()`。[投屏服务声明](src/main/AndroidManifest.xml)

内嵌视频需要让播放器面板盖住页面其他内容时，将 `PlayerPanelHost` 放在播放器和这些内容的共同 Compose 父级内。全屏视频面板直接绘制在播放器区域。请求选集及本次来源线路耗尽由 `PageHost.showEpisodeSheet()` 和 `PageHost.onPlaybackLinesExhausted()` 通知宿主。宿主负责展示页面及选择下一来源，后者返回 `false` 时由播放器显示现有播放失败状态。

音乐页在宿主 `MaterialTheme` 中调用 `MusicPlayerScreen`。宿主可用 `artworkColorScheme` 将封面提取出的颜色种子映射到自己的色板。传入 `null` 时沿用宿主色板。用 `MusicGlassConfig` 配置顶栏玻璃。API 24–30 以及关闭玻璃时使用主题实底，API 31 起可取样模糊，API 33 起可折射和色散。音乐玻璃只取样音乐页的 Compose 背景，视频面板保持实底或渐变遮罩。

DLNA 投屏使用 `CastSheet`、`CastSheetState` 和 `CastVideo`。需要投屏本地文件时，在 `PlayerAppEnv.castMediaPublisher` 接入 `CastMediaPublisher`，返回 `CastMediaPublication` 持有本次远端会话可访问的 HTTP 地址。指定网卡地址用于发布，远端会话结束时调用 `close()` 回收地址。宿主未接入发布器时，普通 HTTP/HTTPS 投屏仍可用。

投屏控制与接收端描述文件也可能走 HTTP，即使媒体地址使用 HTTPS。需要兼容 HTTP 接收端的应用须在宿主 Manifest 上配置 `android:networkSecurityConfig`。能提前确定接收端地址时，在网络策略中按地址配置 `domain-config`。Mini Tool 和界面样例支持发现任意局域网接收端，地址无法写成固定域名清单，因此在各自的应用策略中允许 HTTP。HTTPS 继续使用 Android 的默认信任配置。[Android 网络安全配置](https://developer.android.com/privacy-and-security/security-config)

首版还公开 `MusicPlayerState`、`MusicPlayMode`、`MusicLrc`、`AVBoxTheme`、`AppThemeState`、`ThemeMode`、`ThemeSource`、`filterChipColors`、`playerPressEffect` 和 `playerInSystemPictureInPicture`，供宿主接入播放和主题界面。现有宿主设备测试使用 `PlayerControlApi`、`PlayerUiState`、`VideoPlayerController`、`DanmuHelper`、`SubtitleHelper`、`PlayerUiKvKeys`、`CastPageActivity` 以及 `DLNACastManager.get().devices` 读取实际播放状态。包名为 `com.miniocean404.sdk.player.ui`，自有资源统一在原资源名之前加 `sdk_player_ui_`。

| 原 AVBox UI 符号 | 播放器接入 |
| --- | --- |
| `OverlayRequest`、`OverlaySheet`、`SheetVariant` | `PlayerPanel` 树内底部面板和尾侧渐变面板 |
| `LocalSheetHost`、`SheetHostScaffold` | `PlayerPanelHost` 负责内嵌播放器的面板层级 |
| `LocalSheetDismiss`、`LocalSheetDismissThen` | `LocalPlayerPanelDismiss`、`LocalPlayerPanelDismissThen` |
| `ContinuousSheetTop`、`ContinuousPlayerPanel` | 播放器自有的 36 dp 顶圆角和 32 dp 面板连续圆角 |
| `ImagePalette`、音乐页直接读取 `AppThemeState` | `MusicArtworkPalette` 取色，宿主提供 `artworkColorScheme` |
| `LiquidGlassConfig`、`LocalTopBarGlassBackdrop`、`glassTopBarSurface` | `MusicGlassConfig`、`MusicGlassBackdrop`、`musicGlassSurface` |
| `TopBarActionBox`、`InteractiveHighlight`、`ScallopShape` | 音乐顶栏返回按钮、玻璃按压反馈、`MusicScallopShape` |

## 分享视频和截图

宿主声明自己的 `FileProvider` 子类，设置 `android:exported="false"` 和 `android:grantUriPermissions="true"`。在 `PlayerAppEnv.shareAuthority` 中提供与合并清单一致的 authority。应用通过 `ACTION_SEND` 按 URI 临时授予接收方读取权限。已有授权的视频 `content://` URI 可直接分享，远程视频链接以纯文本分享。[Android FileProvider](https://developer.android.com/reference/androidx/core/content/FileProvider)

| 分享内容 | 路径别名 | 相对宿主 `cacheDir` 的导出目录 |
| --- | --- | --- |
| 视频文件 | `video` | `player-video-share/` |
| 截图和影片分享图 | `image` | `player-image-share/` |

Mini Tool 沿用 `${applicationId}.player.video`、两个别名和导出路径。系统相册的截图保存位置为 `Pictures/MiniTool/`。

独立宿主可以把自己的 Provider authority 设为 `${applicationId}.demo.exports`，测试构建配置 `applicationIdSuffix = ".sharecheck"`。运行时用对应变体的应用 ID 传值，例如 `shareAuthority = "${application.packageName}.demo.exports"`。复用上表的缓存路径，在应用合并清单中核对该 authority 只声明一次。安装独立宿主后，分别从播放器分享本地视频和截图到另一个 App，确认它能打开对应媒体。只依赖 `player` 的宿主在其合并清单中核对没有播放器分享 Provider。

## 窗口适配

内嵌预览、全屏控制层和面板用各自有界容器的宽高调用 `classifyWindowSize`。非预览且可用宽度达到 600 dp 时面板贴尾侧。宽控制栏另需达到 720 dp 且宽大于高。物理铰链上的控件可放入 `HingeSafePane`，视频表面由播放器独立布局。手势取本地像素尺寸，控件和文字用 dp、sp。[SDK 接入](../../../adaptive/README.md)

## 验证

在 SDK 根目录验证控制层、音乐、投屏会话和弹幕等 JVM 测试，并编译设备用例。连接设备后，可运行播放器提示、手势和分享用例。[本地测试](src/test/java/com/miniocean404/sdk/player/ui) · [设备测试](src/androidTest/java/com/miniocean404/sdk/player/ui)

```powershell
.\gradlew.bat :player-ui:testDebugUnitTest :player-ui:lintDebug :player-ui:assembleDebugAndroidTest
.\gradlew.bat :player-ui:connectedDebugAndroidTest
```

## 版权

本模块适配 [AVBox v1.4.0](https://github.com/XiaochangXu/AVBox/tree/bfab6085a734de5385fbaeed6498873ce364f81d) 的 PlayContainer、播放控件、选轨、字幕、弹幕与投屏。保留 AVBox 的 AGPL-3.0 许可和原文件中的版权，包括 Avery 的字幕实现和 J. David Requejo 的字幕格式代码。播放器界面 AAR 携带 [项目许可证](src/main/resources/META-INF/miniocean404-sdk/player-ui/LICENSE) 和 [AVBox 许可证](src/main/resources/META-INF/miniocean404-sdk/player-ui/AVBox-AGPL-3.0.txt)。

## 弹幕工具箱与发弹幕接入

- TVBox 真实播放页的最左弹幕按钮循环「完整 → 精选 → 关闭 → 完整」。横竖屏和工具箱读写同一设置。关闭保留当前集已选来源与播放进度。之前的匹配、搜源和选源沿用 AVBox 流程。
- 无精选标记的源在每 2 秒窗口保留一条，优先取至少 4 个字母或数字的第一条。若 XML 同窗口含 `selected="true"`，优先取该条。此刻列表展示播放位置之前 5 秒内通过同一渲染筛选的候选。
- 皮肤开关作用于当前集本地样式及 XML 的 `skinColor="#RRGGBB"` 边框。现有来源的 XML 和 AVBox JSON 转换可提供彩色、顶部和特效。角色、关键词彩蛋和互动需要来源分别提供角色样式、触发映射和交互数据，现有转换流程只提供普通弹幕字段。「智能防剧透」按明确的剧透提示标记过滤。
- 编辑器在 UI 线程调用 `PlayContainer.appendLocalDanmu(timeMs, text, position, textColor, skinColor)`。时间取当前内核 `currentPosition`，位置支持 `SCROLL`、`TOP`、`BOTTOM`，可传空颜色使用默认文字和无皮肤样式。返回 `true` 时已写入当前播放器会话中的该集时间轴。

从 TVBox 第 1 集加载 `player-test-tracks.mp4`，调用 `checkDanmu(xml, null)` 加载测试资源 `player-danmu-public-7s-15s.xml`。资源保留 CID 279786 的 12 条公开原始文本、样式与时间，删去账号字段。10 秒的完整／精选／关闭候选数为 8／2／0，恢复完整并定位 13 秒后为 9 条。设备用例 `TvBoxUiParityTest.danmuToolboxUsesTheSameEpisodeForModeFilterSeekAndLocalSkin` 还核对渲染层弹幕、屏蔽词和本地皮肤边框。[原始弹幕源](https://comment.bilibili.com/279786.xml)
