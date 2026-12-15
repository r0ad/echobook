# Tasks

## 1. 修复 AI 状态判定同源

- [x] 1.1 先写失败测试：新增 `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/MetaLlmConfigurationIntegrationTest.java`，只配置 `echobook.ai.api-key=test-key`，断言 `/api/v1/meta` 返回 `llm` 且 `ReplyGenerator` 为 `LlmReplyGenerator`；运行 `powershell -File server/mvnw.cmd` 等价命令 `./mvnw -B -pl eb-bootstrap -am -Dtest=MetaLlmConfigurationIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`，确认因 `mode=stub` 失败（RED）。
- [x] 1.2 实现最小修复：在 `eb-application` 新增 `io.r0ad.echobook.application.ai.AiRuntimeStatus`；在 `eb-infrastructure` 新增委托 `AiProperties.usable()/getModel()` 的 `AiPropertiesRuntimeStatus` 适配器；修改 `MetaController` 使用该端口并删除重复规则；重跑 1.1 命令至 GREEN，再运行 `./mvnw -B verify` 全量回归。
- [x] 1.3 验收与收尾：确认 `/api/v1/meta` 仍不暴露 key/base-url；用 Playwright 在真实服务上验证无 key 与临时假 key 两种状态的会话页徽标；记录证据、更新本任务清单并提交，完成后归档本 change。

## 验证记录

- RED：`MetaLlmConfigurationIntegrationTest` 在修复前失败：`JSON path "$.data.ai.mode" expected:<llm> but was:<stub>`；实际 Bean 已是 `LlmReplyGenerator`。
- GREEN：修复后定向测试 `1/1` 通过；评审后全量 `mvnw.cmd -B verify` → BUILD SUCCESS，295 tests / 0 failures / 0 errors / 0 skipped。新增 `AiPropertiesRuntimeStatusTest` 覆盖空白 key、显式空 base-url、`enabled=false`、默认端点与模型透传；集成测试 capabilities 使用 `hasItem("ai")` 强断言。
- 评审：独立评审结论无 Critical / Important；修正两处 Minor（历史依据中关于空白 key 的错误表述、capabilities 空断言）并补适配器单测。
- Playwright（真实后端 + Vite 开发服务，Edge headless）：
  - 无 key：`/api/v1/meta` 为 `ai.mode=stub`、`capabilities=["text-capture","photo-upload","books"]`，会话页徽标为「AI 未配置 · 本地回复」。
  - 临时假 key（只传 `--echobook.ai.api-key=test-key-not-real`，不发送消息）：`/api/v1/meta` 为 `ai.mode=llm`、`ai.model=deepseek-v4-flash`、capabilities 含 `ai`，响应文本不含 key/baseUrl；会话页徽标为「AI 已接入 · deepseek-v4-flash」。
- 文档：`python scripts/check_links.py` → `files 194 bad 0`；`openspec validate fix-ai-status-judgment --strict` → valid。
