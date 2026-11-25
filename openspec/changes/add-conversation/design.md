# Design

## Context

- 已有：多模块 Spring Boot（`io.r0ad.echobook`）、统一信封与错误码、`X-Request-Id`、`X-Demo-User` 鉴权占位、书/讲述/照片 API、Flyway V1（UUID 字符串主键）、H2 dev-lite。
- 约束：P1 仅文字 + 照片；模型走 OpenAI 兼容端点；不引入新重型依赖；domain 不依赖 Spring；测试默认不联网。
- 相关文档：`docs/04` §2.5 / §4.10（表与接口）、`docs/13`（会话与记忆分层）。

## Goals

1. 让书具备「问下一句」的能力，追问引用最近讲述细节，不编造。
2. 消息 append-only，轮次可追溯，会话可暂停/继续。
3. 模型不可用时确定性降级，不阻塞讲述。
4. 建立可复用的 HTTP 级 E2E 骨架；保留真实模型冒烟通道。

## Non-Goals

- 不做实时语音、SSE 生成中的打断、多人会话、记忆抽取（下一 change）。
- 不做前端页面；E2E 只覆盖 HTTP/SSE。
- 不引入 LangGraph4j、向量库、消息队列；单进程同步调用足够。

## Architecture

```
Controller (presentation)
  └─ ConversationService (application)
       ├─ ConversationRepository (domain port)
       ├─ StoryRepository (domain port, existing)
       ├─ ReplyGenerator (domain port)
       └─ Clock
Infrastructure
  ├─ JdbcConversationRepository
  ├─ OpenAiReplyGenerator  ── RestClient ──▶ {baseUrl}/chat/completions
  └─ StubReplyGenerator（未配置 key 或调用失败时）
```

`ReplyGenerator` 端口：

```java
public interface ReplyGenerator {
    Reply generate(ReplyPrompt prompt);   // 永不抛异常；失败返回 Reply.fallback(...)
    record ReplyPrompt(String bookTitle, List<String> recentStories, String userMessage, int replyIndex) {}
    record Reply(String text, boolean fallback, String model) {}
}
```

## Data Model（Flyway V2）

与 V1 一致使用 `VARCHAR(36)` UUID 主键（不采用 docs 的 BIGINT，避免同时存在两套主键类型；docs 后续对齐）。

```sql
CREATE TABLE eb_conversation (
  id VARCHAR(36) PRIMARY KEY,
  book_id VARCHAR(36) NOT NULL,
  storyteller_id VARCHAR(36),
  state VARCHAR(20) NOT NULL,
  last_turn_id VARCHAR(36),
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_eb_conversation_book ON eb_conversation (book_id, updated_at);

CREATE TABLE eb_message (
  id VARCHAR(36) PRIMARY KEY,
  conversation_id VARCHAR(36) NOT NULL,
  turn_id VARCHAR(36) NOT NULL,
  role VARCHAR(16) NOT NULL,          -- user / assistant / system
  content TEXT NOT NULL,
  created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_eb_message_conv ON eb_message (conversation_id, created_at);
```

不变量：消息只插入；`turn_id` 同一轮最多 1 条 user + 1 条 assistant；会话 `book_id` 与路径书一致。

## API（均为既有信封 `{code,message,data,requestId}`）

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/v1/books/{bookId}/conversations` | 开会话，body 可含 `storytellerId`；成员限定 |
| GET | `/api/v1/conversations/{id}` | 会话 + 最近 50 条消息 |
| POST | `/api/v1/conversations/{id}/messages` | body `{"content":"..."}`；同步返回 user + reply |
| GET | `/api/v1/conversations/{id}/stream` | SSE 回放最后一条 assistant 消息（无则先补一条） |
| POST | `/api/v1/conversations/{id}:pause` | 置 paused，记录 `lastTurnId` |

`ConversationView`：`id, bookId, state, lastTurnId, createdAt, updatedAt, messages[]`；`MessageView`：`id, turnId, role, content, createdAt`。

## Sequence：POST /messages

1. 解析当前用户（`X-Demo-User`），`bookService.requireMember`；会话不存在或不属于该书 → `EB-40401`。
2. 校验 `content`：trim 后 1–2000 字，否则 `EB-40001`。
3. 统计该会话 assistant 消息数 `n`：
   - `n >= maxReplies(3)`：插入 user 消息 + 一条 `role=system` 收尾消息（不计入追问数），状态 `finished`，返回两条消息。
   - 否则：插入 user 消息 → 取该书最近 3 条讲述（每条截 300 字）→ 调 `ReplyGenerator` → 插入 assistant 消息 → 状态 `idle`（若本次是第 3 条则 `finished` 前的状态仍 `idle`，第 4 条再收尾）。
4. 任何模型异常由 `ReplyGenerator` 捕获并返回 `[降级] ...`，不影响事务提交。

## LLM 集成

- 配置：`echobook.ai.base-url`（默认 `https://api.deepseek.com/v1`）、`echobook.ai.api-key`（空则 stub）、`echobook.ai.model`（`deepseek-v4-flash`）、`echobook.ai.timeout`（8s）、`echobook.ai.max-replies`（3）。
- 请求：`POST {base-url}/chat/completions`，`messages` = system + user，`temperature=0.7`，`max_tokens=200`；解析 `choices[0].message.content`。
- 系统提示词（v1）：
  ```
  你是家庭回忆录的访谈者。规则：
  1. 一次只问一个问题，问题不超过 40 个汉字。
  2. 优先引用讲述者刚说过的具体细节（人名、地点、物件、年份）。
  3. 不编造讲述中没有的人名、数字、事件、对话。
  4. 不问“为什么”“你有什么感受”，改问“当时是什么样子”“后来呢”。
  5. 只输出问题本身，不解释、不加引号。
  ```
- 失败：超时/非 2xx/解析失败 → `Reply(" [降级] 先记下这一段吧——刚才说的「X」，还想补充点什么？", true, "fallback")`；X 取最近讲述最后 6–12 字，没有则用「这一段」。

## Testing Strategy

1. **Domain 单测**：Conversation/Message 不变量（内容长度、状态、append-only 语义在应用层测）。
2. **Application 单测**：`ConversationServiceTest` 用内存仓储 + fake ReplyGenerator 覆盖成员校验、3 条上限、暂停、降级。
3. **MockMvc 集成**：状态码/信封/SSE 事件序列。
4. **HTTP E2E**（新增 `ConversationE2ETest`，`@SpringBootTest(webEnvironment=RANDOM_PORT)` + `java.net.http.HttpClient`）：真实端口走「建书→写讲述→开会话→发消息→GET 会话→pause」；断言追问引用了讲述原文。
5. **真实模型冒烟**：`RealLlmSmokeTest`，`@Tag("real-llm")` + `@EnabledIfEnvironmentVariable(DEEPSEEK_API_KEY)`；默认 surefire `excludedGroups=real-llm`，显式 `-Dgroups=real-llm -DexcludedGroups=` 运行；无 key 时 skip 并在输出说明。

## Alternatives Considered

- **引入 Spring AI**：P1 只需要一个 chat 调用；自写 RestClient 更小、可控，避免版本线与额外抽象。等记忆/成稿需要多模型编排时再评估。
- **SSE 实时生成**：需要模型流式解析与断线恢复；P1 先回放已完成回复，满足「可读、可重连」，实时生成列入 P2。
- **BIGINT 主键**：与现有 UUID schema 冲突，迁移成本大于收益；继续 UUID。

## Risks

- 模型回复可能仍编造 → 系统提示词 + E2E 断言「引用原文或 [通用提示]」；记忆/事实校验在下一 change 兜底。
- 真实模型测试不稳定 → 只做冒烟、不进门禁；默认 stub 保证可重复。
- SSE 测试易挂起 → 服务端在 `message.done` 后立即 complete；测试端设 10s 超时。

## Migration

- 新增 V2，不改 V1；H2 与 MySQL 均兼容（`TIMESTAMP`、`TEXT`、`VARCHAR`）。
- 配置项全部有默认值，不配置也能启动（stub）。
- 现有 33 个测试保持不变；新增测试独立包，避免共享状态。
