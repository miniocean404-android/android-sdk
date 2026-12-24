# 01: DebugKit 最小接入与构建隔离

**What to build:** 示例应用在调试构建自动初始化并能打开、关闭最小面板，正式构建完全排除调试功能。

**Blocked by:** None (can start immediately)

**Status:** resolved

- [x] Debug 与 QA 在主进程只初始化一次，无需更改业务页面或基类。
- [x] 示例可操作最小入口，重建页面后无重复挂载，其他进程不启动面板。
- [x] 检查关闭压缩的 Release 依赖和 APK，确认无调试组件、资源、权限及空壳调用。
- [x] QA 仅对缺少对应变体的依赖回退至 Debug。检查编译和运行类路径，确保网络模块只选中一个变体，Release 不回退。

## Comments

使用 Provider 和 Application 主进程守卫。样例 PanelTest 与 SecondaryProcessTest 检查重建及独立进程，变体选择和正式包检查见构建记录。 详见[手机端验收记录](../verification.md)。
