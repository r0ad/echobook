# Proposal

## Why

会话已经能追问，但它每次只看见最近一段讲述，问过的人、地点、事件下次就忘。`docs/13-记忆与对话系统.md` 把「书籍记忆」列为 P1 的核心能力：没有记忆，追问会重复、成稿会前后矛盾，家人也无法确认「AI 记住的是不是真的」。

现在补上最小可用的一层：从讲述里抽出候选记忆，落到书级账本，让讲述者/家人确认或忽略；确认后的记忆有原文出处，后续会话与成稿可以引用。

## What Changes

- 新增 `memory` capability：从一段讲述抽取候选记忆（人物/地点/事件/未解问题）。
- 候选记忆先进入 `pending`，必须由书籍成员确认（`confirmed`）或忽略（`dismissed`），不能自动当事实使用。
- 每条记忆必须带出处：`storyId` + 逐字 `quote`（必须是讲述原文的子串）。
- 提供书级列表与状态过滤；重复抽取不产生重复记忆（按 `storyId + type + normalizedValue` 去重）。
- P1 默认使用确定性规则抽取器（可重复、无外部依赖）；真实 LLM 抽取留到后续 change，不在本切片引入。
- Flyway V3 新增 `eb_memory`；HTTP 接口与 DTO；HTTP 级 E2E。

## Capabilities

### New Capabilities

- `memory`: 书籍记忆的抽取、去重、确认/忽略、出处校验与书级查询。

### Modified Capabilities

<!-- 无：conversation 的行为规格未变，本切片只新增记忆能力。 -->

## Impact

- 代码：`eb-domain`（Memory 模型与端口）、`eb-application`（MemoryService、规则抽取器）、`eb-infrastructure`（V3 + JdbcMemoryRepository）、`eb-presentation`（MemoryController、视图）、`eb-bootstrap`（Bean 装配、E2E）。
- 数据：新增表 `eb_memory`，外键语义指向 `eb_book`/`eb_story`（沿用现有不建物理外键的约定）。
- API：`POST /api/v1/stories/{storyId}:extract-memories`、`GET /api/v1/books/{bookId}/memories`、`POST /api/v1/memories/{memoryId}:confirm`、`POST /api/v1/memories/{memoryId}:dismiss`。
- 文档：`docs/04` 补 DDL/API、`docs/13` 标注 P1 已落地范围、`README` 能力表补一句。
- 不引入新依赖；不触碰许可证红线。
