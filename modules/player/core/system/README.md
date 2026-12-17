# 系统 MediaPlayer 内核

`:player-system` 只依赖 `:player-api`。按[通用接入](../common)注册 `com.miniocean404.sdk.player.system.SystemPlayerFactory`，通过 `PlayerEngineType.SYSTEM` 切换。

支持系统可读取的本地文件、已授权的文档 URI 和网络片源。可播放格式和倍速范围取决于设备。暂停时更改倍速会在下次播放时应用。点播续播先定位再播放，Android 8.0 起请求最近帧，Android 7.x 使用系统关键帧定位。无时长的直播流不恢复历史位置。

在 SDK 根目录运行 `./gradlew :player-system:assembleDebug :player-system:lintDebug`。跨内核续播验证见[播放示例](../../../../samples/playback-demo)。
