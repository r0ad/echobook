# Design: add-conversation-context

## Context

- `ConversationService.generateReply` 现在只取 `StoryRepository` 最近 3 段讲述并构造 `ReplyGenerator.Prompt(bookTitle, recentStories, userMessage, replyIndex)`。
- `MemoryRepository.listByBook(bookId, statuses)` 已存在，可按 `MemoryStatus.CONFIRMED` 过滤；`Memory` 含 `type/value/quote/storyId/updatedAt`。
- 两个真实 LLM 追问实现 `LlmReplyGenerator`、`OpenAiReplyGenerator` 各自拼 `userContent`；`StubReplyGenerator` 不调用模型，保持确定性输出。

## Decisions

1. **在应用层组装，domain 只携带结果**
   - 新增 `io.r0ad.echobook.application.conversation.BookContextAssembler`，构造参数 `MemoryRepository`、`limit`（默认 20）。
   - 方法 `List<Memory> assemble(String bookId, String userMessage)`：只查 `CONFIRMED`；按相关度评分降序、`updatedAt` 降序、`id` 升序排序后截断。相关度：对当前输入与 `value + quote` 去除空白后的 2 字滑窗字符 bigram 计算交集数（不依赖分词库或向量库，空输入得 0）。该算法只影响排序，不影响「只有 confirmed 可入上下文」的过滤。
   - 失败降级：`ConversationService` 捕获 `assemble` 抛出的 `RuntimeException`，改用 `List.of()`；不影响回复生成与持久化。

2. **Prompt 增加 `memoryContext` 行列表**
   - `ReplyGenerator.Prompt` 增加第五个组件 `List<String> memoryContext`，构造时 null→空并防御性复制；新增四参兼容构造器（供旧测试与调用方），其 `memoryContext` 为空列表。
- 行格式：`[人物] 父亲 — 出处：讲述 <storyId>「<quote>」`；类型标签按现有 `MemoryType` 枚举：PERSON→人物、PLACE→地点、EVENT→事件、QUESTION→未解问题。仅对已确认记忆调用。
   - 同样最多 20 行（`BookContextAssembler` 截断后保证）。

3. **提示词渲染**
   - `LlmReplyGenerator.userContent` 与 `OpenAiReplyGenerator.userContent` 抽为包内静态方法便于测试；非空时追加区块：
     `这本书里已确认的记忆（仅作为事实，不要编造）：` 后每行 `- <line>`。
   - 空列表不输出该区块。最新用户消息仍放在区块之后。

4. **不改 schema/API**
   - 不新增数据库迁移，避免与并行 p0-1 分支的 V8 冲突；快照持久化后续单独做。

## Risks

- 纯词面 bigram 相关度对同义改写召回有限，但仍有最近更新时间兜底，且不影响过滤正确性。
- 记忆原文可能冗长，当前不限制单条长度（受 `MAX_VALUE_LENGTH=200`、`MAX_QUOTE_LENGTH=1000` 约束）；20 条上限为最坏情况的粗略预算保护，后续可加字符预算。
