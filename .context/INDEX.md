# 工程知识索引

[维护说明](README.md) · [踩坑索引](PITFALLS/INDEX.md)

## [工程流程](00-agent/)

- [开发与验证](00-agent/development.md)
- [本地工单](00-agent/issue-tracker.md) · [分诊标签](00-agent/triage-labels.md)

## [架构与领域](10-architecture/)

- [领域文档约定](10-architecture/domain.md) · [SDK 术语](10-architecture/GLOSSARY.md)
- [扫码、相册与播放器的核心和界面分离](10-architecture/0001-media-core-ui.md)

## [Android SDK](20-android/)

[独立构建与宿主接入](../README.md) · [样例与制品验收](../samples/README.md)

[窗口分级与折叠几何](../modules/adaptive/README.md#窗口分级与折叠几何) · [二维码生成与解码](../modules/qrcode/README.md)

## [组件](30-components/)

[Compose 设计系统和 AVBox 控件](../modules/shared/components/README.md) · [通用工具](../modules/shared/utils/README.md)

[背景取样与效果](30-components/backdrop.md) · [Muse 推挤抽屉](30-components/muse-drawer.md) · [WeUI 来源与迁移范围](30-components/weui.md)

## [服务](40-services/)

[HTTP 文件服务](../modules/fileserver/README.md) · [Shizuku](../modules/shizuku/README.md)

## [公共模块](50-common-modules/)

[偏好设置与最近使用](../modules/shared/datastore/README.md) · [调试网络记录](../modules/shared/network/README.md)

## [功能](60-features/)

- [按需选择播放内核和界面](../modules/player/README.md) · [文件浏览核心](../modules/file-browser/core/README.md) · [文件浏览界面](../modules/file-browser/ui/README.md)
- [播放会话与视频控件](60-features/player.md) · [高级播放核心](../modules/player/core/advanced/README.md) · [高级播放器界面](../modules/player/ui/advanced/README.md)
- [DLNA 接收端验证](PITFALLS/dlna-receiver.md)

## [产品](70-product/)

示例应用入口、导航与初始化流程。

## [性能](80-performance/)

性能测量与已验证的优化方法。

## [参考资料](90-reference/)

[SDK 拆仓与历史追溯](90-reference/split.md)
