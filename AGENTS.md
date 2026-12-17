# 仓库开发指南

## 项目结构

定义模块职责，并遵循标准的 Android 库项目结构。

## 工程知识库

使用 `.context/` 访问工程知识、开发约束以及已知的常见问题（避坑指南）见 `.context/README.md`。

## 跨仓库协作

明确 SDK 模块与接入应用的功能归属，追踪活跃的调用链路，并同步跨 SDK 模块与 Android 宿主项目的接口（或依赖版本）。

## 构建与验证

接入构建配置后进行本地构建，按需进行设备验证。

## 编码规范

遵循一致的编码风格、命名规范、组件使用和日志标准。

新增或修改 SDK 界面时，必须使用仓库的 `adaptive` 模块进行[多屏适配与验证](.context/00-agent/development.md#多屏适配与验证)。

## 提交规范

标准化提交格式，保持变更聚焦，并为 AI 编码的提交打上标签。

## 代理技能

### 问题记录

规格、工单和 Wayfinder 地图使用 `.scratch/` 下的 Markdown 文件。发布、读取或分诊前查[问题记录约定](.context/00-agent/issue-tracker.md)。

### 分诊标签

工单分诊使用[五种默认标签](.context/00-agent/triage-labels.md)。

### 领域文档

仓库采用单上下文布局。探索或维护术语和架构决策时，查[领域文档约定](.context/10-architecture/domain.md)。
