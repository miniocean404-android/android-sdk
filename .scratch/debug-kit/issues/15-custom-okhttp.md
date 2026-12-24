# 15: 自建 OkHttpClient 项目接入

**What to build:** 未采用统一网络 SDK 的项目可在调试工厂安装记录器，正式工厂直接构建普通客户端。

**Blocked by:** 12 网络记录接入与旧能力兼容

**Status:** resolved

- [x] 示例使用真实请求验证显式接入的 Client 可记录，独立 Client 不记录，重复安装和 newBuilder 不重复。
- [x] 不依赖 Hilt、Retrofit 或 ASM。通过源码与发布制品各完成一次接入。
- [x] 正式构建关闭压缩后仍无 DebugKit 依赖、调试调用和空壳。
- [x] 自建工厂明确标识可能发起网络请求的阶段，保留业务拦截器相对顺序。无法确保 Mock 先于鉴权时只声明抓包能力。

## Comments

自建工厂示例使用回环请求。ClientFactoryTest 和 InstalledFactoryTest 验证显式接入、独立客户端、派生和重复安装。 详见[手机端验收记录](../verification.md)。
