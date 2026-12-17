# 播放会话与视频控件

[播放核心](../../modules/player/core/advanced/README.md)维护播放状态和计时。[播放器界面](../../modules/player/ui/advanced/README.md#宿主接入)把视频、控件和手势组合在 `PlayContainer` 中。宿主提供片源、选集和页面导航。术语见 [SDK 术语表](../10-architecture/GLOSSARY.md#播放核心)。

## 页面交接

宿主把当前媒体、来源和选线方式封装为 `PlaybackSession`，调用 `PlayContainer.setData(session)`。选集和线路耗尽通过 `PageHost` 回到宿主处理。

点播页面交接时，[PlaybackEngine](../../modules/player/core/advanced/src/main/java/com/miniocean404/sdk/player/PlaybackEngine.kt) 通过 `detachForHandover` 保留播放并记录会话和剧集。下一页调用 `takePageHandover` 时，只有同一个会话实例且 `playbackKey()` 仍相同才能接续。第一次请求就会消耗这次交接，即使请求不匹配。

## 定时关闭

[定时面板](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerSleepTimerPanel.kt)位于「更多」快捷网格下方，可选「不开启」「播完当前」、30 分钟、60 分钟或自定义时长。自定义小时和分钟在点「完成」时生效。

| 选择 | [PlaybackSleepTimer](../../modules/player/core/advanced/src/main/java/com/miniocean404/sdk/player/PlaybackSleepTimer.kt) 的行为 |
| --- | --- |
| 固定时长 | 从确认时开始计时，范围为 1 分钟至 23 小时 59 分钟。暂停、旋转、切到后台和同一影片内切集都沿用原截止时刻。重新确认时长会替换原截止时刻。 |
| 播完当前 | 本集结束时停止播放，优先于连播和循环。切到另一集会清除选择。切换线路后仍能匹配同一集时保留选择。 |
| 不开启 | 取消定时并清除截止时刻。 |

影片 `id` 或 `name` 变化时清除定时。到期后先清除选择，再停止播放。[媒体切换](../../modules/player/core/advanced/src/main/java/com/miniocean404/sdk/player/PlaybackController.kt) · [定时测试](../../modules/player/core/advanced/src/test/java/com/miniocean404/sdk/player/PlaybackSleepTimerTest.kt)

## 控制层与面板

黑色渐隐衬托白色文字和图标，青色 `#00BEBE` 强调播放进度和选中状态。顶栏和底栏从各自边缘滑入并淡入，收起时反向滑出并淡出，进出各 120 ms。[控制层动效](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerControlsAnimation.kt)

宽控制栏和侧边面板各有独立的[宽度条件](../../modules/player/ui/advanced/README.md#窗口适配)。按播放区域的实际大小选择布局。

- **宽控制栏**　顶部先放时间、网络与电量，下一行左侧放返回、标题和播放模式，右侧放画面比例等快捷项。底部第一行放播放、跳转、进度和时间，第二行放弹幕等操作。左右快捷键与上下控制区保留间距。
- **竖屏控件**　顶栏提供 TV、分享和更多。底栏依次为播放、当前时间、进度、总时长和弹幕开关，最右为宿主的转横屏键预留空间。窄窗或大字号放不下时间时，将两处时间移到操作行上方，进度条及右侧两键各保留 48 dp 触区。弹幕设置、写弹幕及字幕从更多进入。收栏后保留左上返回，点视频重新展开。
- **面板**　侧边面板从尾侧滑入，黑色背景向视频侧渐隐。窄窗与内嵌预览使用 `#171717` 实底的底部面板。打开面板时隐藏顶栏、底栏和侧键。更多页用网格排列快捷操作，设置项按组排列。
- **选集和轨道**　选集打开时定位到当前集，左侧缩略图叠加播放标记，右侧标题最多两行。画质、音质和滤镜共用一条滚动列表。顶栏固定显示三个区段和当前轨道值，高亮跟随滚动，点顶栏可跳到相应区段。卡片展示媒体实际提供的轨道。

[控制层](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerOverlay.kt) · [顶栏](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerTopBar.kt) · [底栏](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerBottomBar.kt) · [面板外壳](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerSettingsDrawer.kt) · [更多](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerParamsSheet.kt)

## 手势与播放模式

- **进度**　点按或拖动进度条按轨道位置预览。横划视频以落指时的播放位置为起点，横划整个播放区域对应 120 秒。两种拖动共用预览，画面变暗、滑块放大，中央目标时间、细进度线和底部滑块同步更新。松手跳转，取消触摸保留实际播放位置。
- **亮度与音量**　左半屏上下滑调窗口亮度，右半屏调媒体音量。顶部居中的胶囊显示图标和当前值。累计滑过播放区高度的 5% 后收为细条，折返也计入距离。松手后淡出，退场中再次滑动从当前形状展开。更多面板的亮度条读写同一窗口亮度。
- **倍速**　普通倍速和长按倍速分别保存，共用 0.25× 至 3× 的自定义滑块。面板按宽度分一至三列，当前倍速用浅色实底标记。长按时顶部胶囊显示实际倍率，三角按快进或快退方向依次亮起。开启「长按上滑锁定倍速」后，长按上滑并松手锁定快进，再次长按下滑并松手恢复原速。临时快进或左屏快退松手后恢复原速。
- **播放模式**　标题旁的胶囊展开两行菜单，「正常模式」用青色标记。「边看边玩」在右下角继续播放。三击视频则暂停，画面和字幕一起在 360 ms 内缩到右下角的 16∶9 圆角窗口。暂停广告占位由左侧深蓝灰大块和右上浅蓝灰横幅组成。点「继续播放」放大画面并续播，按返回键放大画面并保留暂停状态。

[手势识别](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/VideoGestureLayer.kt) · [手势动作](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/controller/VideoGestureActionsImpl.kt) · [倍速](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerSpeedPanel.kt) · [缩窗动效](../../modules/player/ui/advanced/src/main/java/com/miniocean404/sdk/player/ui/PlayerSurfaceHost.kt)

## 分享、投屏与后台播放

- 更多首格和竖屏分享键可选当前画面、海报或剧照。快门将本次视频帧缩成右侧缩略卡。点卡片可单独控制导出图中的弹幕和影片资料。关闭按钮显示剩余时间，重新截图后重新计时。[分享与导出](../../modules/player/ui/advanced/README.md#分享视频和截图)
- TV 键和更多里的投屏入口都可搜索同网 DLNA 设备。接收端播放与遥控需要[单独验证](../PITFALLS/dlna-receiver.md)。
- 更多面板的「后台播放」控制普通视频退到桌面后的行为。开启后，系统媒体卡操作当前播放会话。[媒体服务接入](../../modules/player/core/advanced/README.md#接入)

## 验证

按[界面测试入口](../../modules/player/ui/advanced/README.md#验证)分别检查宽布局、紧凑布局和内嵌预览。确认标题和时间不会挤进相邻按钮，控制层和设置面板能正常打开、关闭和恢复。[竖屏布局测试](../../modules/player/ui/advanced/src/test/java/com/miniocean404/sdk/player/ui/PortraitTransportTest.kt)覆盖窄窗大字号和转屏键预留空间。
