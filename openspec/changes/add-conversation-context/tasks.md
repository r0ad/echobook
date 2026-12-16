# Tasks: add-conversation-context

## 1. 上下文组装与会话注入

- [x] 1.1 编写失败测试：`BookContextAssemblerTest` 覆盖仅 confirmed、跨书隔离、按相关度与更新时间排序、20 条上限；`ConversationServiceTest` 增加确认记忆进入 Prompt 与仓储异常降级。
  - 验证：`cd server && ./mvnw.cmd -q -pl eb-application -am test -Dtest=BookContextAssemblerTest,ConversationServiceTest` 先失败
- [x] 1.2 实现 `ReplyGenerator.Prompt.memoryContext`、`BookContextAssembler`、`ConversationService` 接入，使上述测试通过。
  - 验证：同上命令通过

## 2. LLM 提示词渲染与配置

- [x] 2.1 编写失败测试：`LlmReplyGeneratorTest`、`OpenAiReplyGeneratorTest` 验证有/无确认记忆时用户提示词的内容；更新 `ApplicationConfig` 构造 `ConversationService` 所需依赖并让 Spring 启动测试通过。
  - 验证：`cd server && ./mvnw.cmd -q -pl eb-infrastructure -am test -Dtest=LlmReplyGeneratorTest,OpenAiReplyGeneratorTest` 先失败
- [x] 2.2 实现两个生成器的确认记忆区块渲染与 `ApplicationConfig` 装配。
  - 验证：同上命令通过

## 3. 全量验证与文档

- [x] 3.1 同步 `README.md` 与 `ROADMAP.md` 已落地能力说明。
- [x] 3.2 运行全量 `cd server && ./mvnw.cmd -B verify`、`openspec validate add-conversation-context --strict`、`python scripts/check_links.py`；汇报真实通过数与 git 状态。
