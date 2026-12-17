# DLNA 搜索通过后仍需验证接收端

搜索、刷新和返回流程在设备列表为空时也能通过。即使已发现设备，接收端仍可能无法访问媒体地址。分开记录发现、起播和遥控结果。

1. 在同一 Wi-Fi 下准备可控的实体接收端。刷新设备列表，记录目标设备是否出现。没有选中接收端时，起播和遥控均记为未验证。
2. 选择目标设备，分别投送接收端可访问的网络直链和宿主发布的本地视频。观察接收端画面和时间码是否持续前进。
3. 依次暂停、继续和停止，对照接收端实际状态与手机反馈。本地视频还要在远端会话结束后确认临时地址已回收。

发布器和网络配置见[宿主接入](../../modules/player/ui/advanced/README.md#宿主接入)。[遥控状态测试](../../modules/player/ui/advanced/src/test/java/com/miniocean404/sdk/player/ui/cast/CastPlaybackTest.kt)和[媒体发布测试](../../modules/player/ui/advanced/src/test/java/com/miniocean404/sdk/player/ui/cast/CastMediaSessionsTest.kt)覆盖回执、超时及资源回收。实体接收端的结果由接入项目按设备和构建单独记录。
