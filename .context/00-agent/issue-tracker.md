# 问题记录

在仓库的 `.scratch/` 下用 Markdown 管理规格、工单和分诊状态。

## 发布与读取

- 每项功能使用独立的 `.scratch/<feature-slug>/` 目录。`/to-spec` 将规格写到该目录的 `spec.md`。
- `/to-tickets` 将每张实现工单写到 `.scratch/<feature-slug>/issues/<NN>-<slug>.md`。按依赖顺序从 `01` 开始编号，用 `Blocked by:` 写明前置工单。
- 读取时优先使用工单路径。只给编号时，在当前功能目录的 `issues/` 中查找。同号跨功能时用功能名称或完整路径确认。
- 规格或工单需要分诊时，在文件开头附近用 `Status:` 记录[分诊标签](triage-labels.md)。工单的评论和讨论历史追加到文末的 `## Comments` 小节。

## 分诊记录

分诊时查 `.out-of-scope/*.md` 中以往拒绝的功能请求。维护者确认拒绝后，按概念记录决定、理由和工单路径，再从工单评论链接该记录。

## Wayfinder

- 地图为 `.scratch/<effort>/map.md`，正文沿用 `/wayfinder` 的地图模板。
- 决策工单为 `.scratch/<effort>/issues/<NN>-<slug>.md`，从 `01` 编号，用 `Type:` 标记 `research`、`prototype`、`grilling` 或 `task`。依赖用 `Blocked by: NN, NN` 记录。
- 按编号选择最先满足条件的工单。依赖工单须全部为 `resolved`，当前工单处于开放且未认领状态。开始前写入并保存 `Status: claimed`。
- 解决后在 `## Answer` 追加答案，保存 `Status: resolved`，再在地图的 `Decisions so far` 追加摘要和工单链接。
