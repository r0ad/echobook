# Proposal

## Why

P1 的主路径是「文字 + 照片」讲述，但只有输入框时，讲述者往往写两段就停——不知道还能讲什么。docs/13 认定的核心能力是「一次只问一个、引用原话追问、下次不重复问」；没有会话能力，记忆、成稿、整理都失去上游原料。

现在 P0 骨架与讲述/照片 API 已跑通，下一步应让书「会问」，把散段讲述变成可继续的对话。同时把 HTTP 级端到端测试补齐，后续每个切片都复用同一套 E2E 验收。

## What Changes

- 新增 `conversation` 能力：为某本书开会话、追加用户消息、由模型生成下一条追问、按 append-only 语义保存消息、支持暂停与恢复。
- 每轮最多 3 次追问（配置可调），追问必须引用最近讲述里的具体细节；无模型可用时退回确定性提示，不阻塞讲述。
- 新增 LLM Provider 端口（OpenAI 兼容 `POST {baseUrl}/chat/completions`），配置驱动；测试默认使用确定性 stub，真实 DeepSeek 调用作为独立冒烟测试（缺 `DEEPSEEK_API_KEY` 时 skip 并说明）。
- 新增 HTTP 级端到端测试骨架：真实启动 Spring Boot（随机端口），经 REST 完成「建书 → 写讲述 → 开会话 → 发消息 → 收到追问 → 暂停」。
- 数据库新增 `eb_conversation`、`eb_message`（Flyway V2），并对书成员做隔离：非成员一律 404。

## Capabilities

### New Capabilities

- `conversation`: 书籍会话的创建、消息追加、追问生成、SSE 流式返回、暂停与恢复，以及会话对书成员的访问控制。

### Modified Capabilities

（无：本次不修改既有 `book-core` / `platform-foundation` 的行为要求。）

## Impact

- `server/eb-domain`：新增 `conversation` 包（Conversation、Message、ConversationRepository、ReplyGenerator 端口）。
- `server/eb-application`：新增 `ConversationService`（追问上限、成员校验、上下文拼装）。
- `server/eb-infrastructure`：Flyway `V2__conversation.sql`、JDBC 仓储、OpenAI 兼容 `LlmClient` 与 stub 实现、配置绑定。
- `server/eb-presentation`：新增 `/api/v1/books/{bookId}/conversations`、`/api/v1/conversations/{id}`、`.../messages`、`.../stream`、`...:pause`。
- `server/eb-bootstrap`：新增 E2E 测试类与 `application-e2e.yml`；新增可选真实模型冒烟测试。
- 文档：`docs/04` 补充 P1 实际字段（与 DDL 对齐）；`ROADMAP.md` 勾选 M1 会话项。
- 无破坏性变更；现有 33 个测试保持全绿。
