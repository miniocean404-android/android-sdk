# VLC 内核

`:player-vlc` 提供 `com.miniocean404.sdk.player.vlc.VlcPlayerFactory`，按[通用接入](../common)注册后，可用 `PlayerEngineType.VLC` 切换。依赖 [VideoLAN libVLC Android](https://code.videolan.org/videolan/libvlcjni) 的 `org.videolan.android:libvlc-all` AAR，版本见[依赖目录](../../../../gradle/libs.versions.toml)。JNI 保留规则由本模块提供。

- 支持文件路径、文件 URI、已授权的 `content://` 文档及网络地址。宿主负责读取授权和联网权限。文档提供方须支持打开文件描述符，续播和拖动还要求片源可定位。
- HTTP 请求头支持 `User-Agent` 和 `Referer`。传入其他请求头会通过 `PlayerState.error` 报错。
- 当前共用单个视频 Surface，VLC 使用软件解码。高分辨率、高码率片源需在目标设备验证流畅度与功耗。
- 切换时保留进度、播放意图和倍速。释放时在主线程解绑输出与回调，在后台停止播放器并关闭文件描述符。
