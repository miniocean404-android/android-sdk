# Android SDK 术语

## 播放核心

**播放内核（Player Kernel）**
[player](../../modules/player/README.md) 中由 `ExoPlayer`、`PlayerEngine` 和 `KernelPlayer` 组成的底层播放能力。
_Avoid_: 播放器 UI、视频页面

**页面容器（Player View）**
[MyVideoView](../../modules/player/src/main/java/com/miniocean404/sdk/player/MyVideoView.kt) 及其父类 `AppPlayerView` 提供的 View 级渲染与控制入口。
_Avoid_: 播放页

**播放会话（Playback Session）**
宿主通过 [PlaybackSession](../../modules/player/src/main/java/com/miniocean404/sdk/player/PlaybackSession.kt) 传入当前媒体、来源标识和是否由用户手动选线。页面交接与定时行为见[播放会话与控件](../60-features/player.md)。
