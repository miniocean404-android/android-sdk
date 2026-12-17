# Media3 ExoPlayer 内核

`:player-exo` 公开 `com.miniocean404.sdk.player.exo.ExoPlayerFactory`。依赖 Media3 ExoPlayer、HLS、DASH，通过默认数据源读取本地文件和网络媒体。HTTP 请求头按片源单独配置。

按[通用接入](../common)注册工厂即可。单独选择该模块不会引入 IJK 原生库或高级播放器的后台服务。
