# 任务

## 1. LLM 客户端与追问

- [x] 1.1 先写 `ChatCompletionClient` 契约与 `LlmReplyGeneratorTest`（fake 客户端：成功、超时、空回复、`[降级]` 回退），运行 RED
  验证：`cd server && ./mvnw -B -pl eb-infrastructure -am test -Dtest=LlmReplyGeneratorTest`
- [x] 1.2 实现 `ChatCompletionClient`/`OpenAiChatCompletionClient`/`LlmReplyGenerator`，GREEN
  验证：同一命令通过；再跑 `./mvnw -B -pl eb-infrastructure -am test`
- [x] 1.3 `ApplicationConfig` 按 `AiProperties.usable()` 装配 `LlmReplyGenerator`（否则 Stub），提交
  验证：`./mvnw -B -pl eb-bootstrap -am test -Dtest=ConversationControllerTest`

## 2. 引用优先成稿

- [x] 2.1 先写 `LlmDraftGeneratorTest`（成功 JSON、markdown 围栏、quote 不在原文、全坏回退、坏 JSON 回退），RED
  验证：`./mvnw -B -pl eb-infrastructure -am test -Dtest=LlmDraftGeneratorTest`
- [x] 2.2 实现 `LlmDraftGenerator` + 提示词，GREEN；`AiProperties` 增 `draftTimeout`
  验证：同上通过
- [x] 2.3 `ApplicationConfig` 装配 LLM 成稿器；`DraftServiceTest` 全绿
  验证：`./mvnw -B -pl eb-application -am test -Dtest=DraftServiceTest`

## 3. 记忆抽取

- [x] 3.1 先写 `LlmMemoryExtractorTest`（成功、非法 type、quote 不在原文、坏 JSON 回退规则），RED
  验证：`./mvnw -B -pl eb-infrastructure -am test -Dtest=LlmMemoryExtractorTest`
- [x] 3.2 实现 `LlmMemoryExtractor` + 提示词，GREEN；`ApplicationConfig` 装配
  验证：同上通过；`MemoryServiceTest` 通过

## 4. 端到端与冒烟

- [x] 4.1 写 `RealLlmAiE2ETest`（`@Tag("real-llm")`，缺 key skip）：建书→讲述→会话追问→成稿→记忆，断言非降级、quote 逐字、候选 pending
  验证：`set -a; . ../.env; set +a; ./mvnw -pl eb-bootstrap -am test -Dtest=RealLlmAiE2ETest -Dsurefire.excludedGroups= -Dgroups=real-llm`
- [x] 4.2 跑既有全链 E2E（无 key）与 `./mvnw -B verify`，确认无网络也能过
  验证：`./mvnw -B verify` BUILD SUCCESS

## 5. 文档与收尾

- [x] 5.1 更新 `docs/05`（实现进度）、README/AGENTS/ROADMAP（AI 已接入、无 key 降级、冒烟命令）
  验证：`python scripts/check_links.py`
- [x] 5.2 全量门禁：`mvnw verify`、`pnpm test/build`、`pnpm e2e`、compose、`openspec validate integrate-ai --strict`
  验证：命令输出
- [x] 5.3 `--no-ff` 合并 main、删 worktree、勾 5.3 提交并签出 main
  验证：`git log --oneline --graph -8`
