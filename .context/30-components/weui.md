# WeUI 公共组件来源

## 来源

上游为 [chengdongqing/WeUI](https://github.com/chengdongqing/WeUI)，基于提交 [`17fa2d87c0936c7f41381043e8cb059e51438112`](https://github.com/chengdongqing/WeUI/tree/17fa2d87c0936c7f41381043e8cb059e51438112) 适配。组件保留 Apache License 2.0，见随库分发的[第三方声明](../../modules/shared/components/src/main/resources/META-INF/miniocean404-sdk/components/THIRD_PARTY_NOTICES.txt)和[许可证](../../modules/shared/components/src/main/resources/META-INF/miniocean404-sdk/components/Apache-2.0.txt)。

## 迁移范围

[组件 SDK](../../modules/shared/components/README.md#设计系统) 的 [weui 目录](../../modules/shared/components/src/main/kotlin/com/miniocean404/sdk/components/weui)收录主题、界面工具和下列控件。表内沿用上游名称。

| 用途 | 控件 |
| --- | --- |
| 操作与选择 | Button、Badge、Checkbox、Radio、Switch、Slider |
| 输入与选取 | Input、Textarea、SearchBar、Picker、DatePicker、TimePicker |
| 弹层与反馈 | Dialog、Popup、ActionSheet、Toast、InformationBar、ContextMenu |
| 加载与进度 | Loading、LoadMore、Progress、CircleProgress、DashboardProgress |
| 导航与列表 | Steps、Swiper、RefreshView、TabView、SwipeAction、Skeleton、Tree |
| 页面与展示 | Screen、CardList、Rate |

## 未迁移

上游 `app` 和 `feature` 中的产品演示留在原项目。`com.miniocean404.sdk:components` 不包含 CameraX 拍摄、媒体选择、录音与播放、图库、裁剪、系统服务、硬件接口、网络演示、图表、扫码、地图及扩展示例页面。

## 修改说明

- Kotlin 包名统一到 `com.miniocean404.sdk.components.weui` 下。资源名加 `sdk_components_` 前缀，通过 `com.miniocean404.sdk.components.R` 访问。
- 接入 `MiniTheme` 和主题模式，补充无障碍语义和页面所需的兼容参数。
- 移除对示例页面、数据库、权限和系统服务的依赖。
