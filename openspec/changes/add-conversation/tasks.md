# Tasks

## 1. 会话领域与应用层

- [x] 1.1 领域模型与端口：`Conversation`、`Message`、`ConversationState`、`MessageRole`、`ConversationRepository`（保存/查询/追加消息/统计 assistant 数/更新状态/记录 lastTurnId）、`ReplyGenerator`；先写 `ConversationTest` / `MessageTest` 失败用例。
  - 验证：`cd server && ./mvnw -B -pl eb-domain test`（先红后绿）
- [x] 1.2 应用服务：`ConversationService.create/detail/lastAssistant/postMessage/pause`，成员校验、1–2000 字校验、追问上限 3、轮次生成；先写 `ConversationServiceTest`（内存仓储 + fake generator）。
  - 验证：`cd server && ./mvnw -B -pl eb-application test`

## 2. 持久化与模型适配

- [x] 2.1 Flyway `V2__conversation.sql`（`eb_conversation`、`eb_message`）与 `JdbcConversationRepository`；H2/MySQL 兼容。
  - 验证：`cd server && ./mvnw -B -pl eb-infrastructure test`（含仓储集成测试，H2）
- [x] 2.2 `StubReplyGenerator` + `OpenAiReplyGenerator`（`RestClient`，超时 8s，失败返回 `[降级]`）+ `AiProperties` 配置绑定；用 JDK `HttpServer` 写成功/超时两个失败测试。
  - 验证：`cd server && ./mvnw -B -pl eb-infrastructure test`

## 3. HTTP 接口

- [x] 3.1 控制器：`POST /books/{bookId}/conversations`、`GET /conversations/{id}`、`POST /conversations/{id}/messages`、`POST /conversations/{id}:pause`；DTO + 成员/404/400 映射。
  - 验证：`cd server && ./mvnw -B -pl eb-presentation test`
- [x] 3.2 SSE：`GET /conversations/{id}/stream` 回放最后一条 assistant 消息，事件序列 `conversation.state` → `message.delta`* → `message.done`；无 assistant 时先补一条。
  - 验证：MockMvc 测试断言 `text/event-stream` 与事件名

## 4. 端到端验收

- [x] 4.1 `ConversationE2ETest`（`webEnvironment=RANDOM_PORT` + `HttpClient`）：建书 → 写含「城南电影院」的讲述 → 开会话 → 发消息 → 断言回复引用该片段 → GET 会话 → pause → 继续一条。
  - 验证：`cd server && ./mvnw -B -pl eb-bootstrap -Dtest=ConversationE2ETest test`
- [ ] 4.2 `RealLlmSmokeTest`（`@Tag("real-llm")`，`@EnabledIfEnvironmentVariable`）：`DEEPSEEK_API_KEY` 存在时用 `deepseek-v4-flash` 真实调用一次；surefire 默认 `excludedGroups=real-llm`。
  - 验证（有 key）：`cd server && DEEPSEEK_API_KEY=... ./mvnw -B -pl eb-bootstrap -Dgroups=real-llm -DexcludedGroups= -Dtest=RealLlmSmokeTest test`

## 5. 收尾

- [ ] 5.1 文档同步：`docs/04` §2.5/§4.10 标注 UUID 主键与 P1 实现口径；`ROADMAP.md` M1 勾选会话；`README` 状态段补「会话追问」。
  - 验证：`python scripts/check_links.py`
- [ ] 5.2 全量验证：`./mvnw -B verify`（含 E2E）、`docker compose --env-file .env.example config`、`openspec validate add-conversation --strict`。
  - 验证：全部退出码 0，测试数 > 33
- [ ] 5.3 合并：`--no-ff` 合并回 main、删除 worktree、签出 main、勾选本文件并提交。
  - 验证：`git log --oneline --graph -6`、`git status --short`
