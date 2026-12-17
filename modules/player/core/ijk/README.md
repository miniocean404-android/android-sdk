# IJK 内核

`:player-ijk` 公开 `com.miniocean404.sdk.player.ijk.IjkPlayerFactory`，使用 [GSYIjkJava](https://github.com/CarGuo/GSYIjkJava) 的 Java 接口与 [GSYVideoPlayer](https://github.com/CarGuo/GSYVideoPlayer) 的 IJK 原生库。具体 Maven Central 坐标见[依赖配置](build.gradle.kts)。无需 GSY 界面或 ExoPlayer。

按[通用接入](../common)注册工厂。原生库支持 ARM 32 位、ARM 64 位及 x86_64。使用本地文档 URI 时宿主应先取得读取权限，提供方须能打开文件描述符。Java 接口的 JNI 保留规则由本模块提供。
