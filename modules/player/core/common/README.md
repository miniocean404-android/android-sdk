# 可切换播放内核

`:player-api` 提供前台播放控制器、状态和视频输出。依赖一个或多个内核即可传递获得 API。各内核不依赖任何控制面板，也无需初始化高级播放器服务。

```kotlin
dependencies {
    implementation(project(":player-exo"))
    implementation(project(":player-ijk"))
}
```

```kotlin
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.api.PlayerEngineType
import com.miniocean404.sdk.player.api.PlayerSource
import com.miniocean404.sdk.player.exo.ExoPlayerFactory
import com.miniocean404.sdk.player.ijk.IjkPlayerFactory

val controller = PlayerController(context, listOf(ExoPlayerFactory, IjkPlayerFactory))
controller.open(PlayerSource(uri))
controller.switchEngine(PlayerEngineType.IJK)
```

控制器在主线程使用。首个工厂是默认内核，注册 ID 必须唯一。仅需一种内核时，保留对应依赖和工厂即可。业务层可观察 `controller.state`，Compose 使用 `key(controller) { AndroidView(factory = controller::createVideoView) }` 绑定输出。视图按容器尺寸等比居中，销毁视图只解绑画面。宿主负责后台暂停并在会话结束时调用 `release()`。完整接入见[示例](../../../../samples/playback-demo)。

切换会重新打开同一片源，沿用请求头、倍速、播放意图和点播位置。暂停中切换仍暂停，播完后切换停在开头。切换需要重新准备，直播、无索引媒体和不支持精确定位的格式不保证恢复到相同帧。失败由 `PlayerState.error` 报告，可显式调用 `play()` 重试或切换内核。

## 接入第三方内核

实现 `PlayerEngineFactory`，用独立的 `PlayerEngineType("名称")` 标识内核。每次打开片源时创建新的 `PlayerEngine`。实现应接受准备前的画面绑定、保留准备期间的控制指令并在主线程通知状态变化。控制器在播放中每 250 毫秒读取一次进度，释放时由内核解绑回调并回收资源。具体实现见 [Exo](../exo) 和 [IJK](../ijk)。

在 SDK 根目录运行 `./gradlew :player-api:testDebugUnitTest :player-exo:assembleDebug :player-ijk:assembleDebug`。
