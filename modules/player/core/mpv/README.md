# MPV 播放内核

`:player-mpv` 公开 `com.miniocean404.sdk.player.mpv.MpvPlayerFactory`。将它传给 [PlayerController](../common/README.md) 的工厂列表即可切换到 `PlayerEngineType.MPV`。模块依赖 Maven Central 的 [mpv-android-lib-android](https://central.sonatype.com/artifact/io.github.aryan447/mpv-android-lib-android/0.1.1)，最低 API 24。

原生实例按片源创建，支持本地路径、`file://`、授权的 `content://` 与 HTTP(S) 请求头。网络播放由宿主声明 `android.permission.INTERNET`。切换前保留目标位置、倍速和播放意图，解绑 Surface 后异步销毁旧实例。文件描述符保留到原生实例关闭。

## 打包和验证

- JNI 反射依赖的名称见 [consumer-rules.pro](consumer-rules.pro)。AAR 内的 arm64-v8a 和 x86_64 原生库均按 16 KB 对齐。
- 与 VLC 3.7.8 一同打包时，两者均带有 `libc++_shared.so`。沿用[播放示例](../../../../samples/playback-demo/build.gradle.kts)的依赖顺序和打包约定，确保 APK 使用 MPV 随附版本。VLC 的版本缺少 MPV 引用的 `_ZNSt6__ndk113__hash_memoryEPKvm`。升级时重新检查两种 ABI 并实测双向切换。
- 在 SDK 根目录运行 `./gradlew :player-mpv:testDebugUnitTest :player-mpv:lintDebug`。在示例中播放视频，暂停并跳转后切换内核，检查位置、画面、声音及旋转后的 Surface 恢复。
