# Change: add-conversation-context

## Why

「记忆」模块已经能抽取、确认和忽略记忆，但会话追问的提示词只带书名、最近讲述和本轮用户输入，模型看不到已经确认的书籍事实，只能反复追问用户已经确认过的人与地点。需要把「只使用 confirmed 记忆」的上下文接入追问链路，同时保证未确认与已忽略内容不会进入提示词，跨书记忆不串用。

## What Changes

- 新增应用层 `BookContextAssembler`，从 `MemoryRepository` 读取当前书的 `CONFIRMED` 记忆，按与当前输入的词面相关度、更新时间、id 确定性排序，最多取 20 条，渲染为带类型、内容、出处 `storyId` 与原文引用的上下文行。
- `ConversationService` 在生成追问前组装上下文并放入 `ReplyGenerator.Prompt`；组装失败时降级为空上下文，不阻塞会话落盘。
- `LlmReplyGenerator` 与 `OpenAiReplyGenerator` 的用户提示词加入确认记忆区块，并指示模型只把该区块当作已确认事实、不要编造未见内容。
- 无 HTTP API 变更、无数据库 schema 变更、无新增依赖。

## Non-goals

- 本轮不做冲突检测 / `memory_conflict` 状态与确认流（属 p0-2 另一半，另立 change）。
- 不持久化 `context_snapshot`，不做向量检索、不做跨轮 L1 摘要。
- 不改前端界面。

## Impact

- `server/eb-application`（会话应用服务、上下文组装器及测试）
- `server/eb-domain`（`ReplyGenerator.Prompt` 增加确认记忆上下文）
- `server/eb-infrastructure`（两个 LLM 追问生成器与配置装配、测试）
- 文档：`README.md`、`ROADMAP.md` 同步已落地能力

无需单独设计文档：变更复用既有 memory/conversation 端口，改动面小，设计与验收写入本 change 的 `design.md`。
