# Android SDK 术语

## 扫码

**多码点选**
同一画面中识别出多个码时，用户通过码所在位置选择要查看的结果。

## 相册

**最近项目**
汇集用户已授权访问的各个相册中的照片和视频，按时间从新到旧排列。

**媒体分类**
在**最近项目**或某个相册内筛选媒体的条件，包括全部、照片、视频、实况图和全屏图。「全部」表示不按媒体分类筛选。

**全屏图**
按正确方向显示后，宽度大于 1440 像素、高度大于 2560 像素且高度大于宽度的照片。与相册窗口是否全屏无关。

**滑动多选**
手指连续划过多个缩略图，一次选中或取消选中多项媒体的操作。

## 播放核心

**播放内核（Player Kernel）**
[player](../../modules/player/core/advanced/README.md) 中由 `ExoPlayer`、`PlayerEngine` 和 `KernelPlayer` 组成的底层播放能力。
_Avoid_: 播放器 UI、视频页面

**页面容器（Player View）**
[MyVideoView](../../modules/player/core/advanced/src/main/java/com/miniocean404/sdk/player/MyVideoView.kt) 及其父类 `AppPlayerView` 提供的 View 级渲染与控制入口。
_Avoid_: 播放页

**播放会话（Playback Session）**
宿主通过 [PlaybackSession](../../modules/player/core/advanced/src/main/java/com/miniocean404/sdk/player/PlaybackSession.kt) 传入当前媒体、来源标识和是否由用户手动选线。页面交接与定时行为见[播放会话与控件](../60-features/player.md)。
