# Tasks

## 1. 修复 AI 状态判定同源

- [x] 1.1 先写失败测试：新增 `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/MetaLlmConfigurationIntegrationTest.java`，只配置 `echobook.ai.api-key=test-key`，断言 `/api/v1/meta` 返回 `llm` 且 `ReplyGenerator` 为 `LlmReplyGenerator`；运行 `powershell -File server/mvnw.cmd` 等价命令 `./mvnw -B -pl eb-bootstrap -am -Dtest=MetaLlmConfigurationIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`，确认因 `mode=stub` 失败（RED）。
- [x] 1.2 实现最小修复：在 `eb-application` 新增 `io.r0ad.echobook.application.ai.AiRuntimeStatus`；在 `eb-infrastructure` 新增委托 `AiProperties.usable()/getModel()` 的 `AiPropertiesRuntimeStatus` 适配器；修改 `MetaController` 使用该端口并删除重复规则；重跑 1.1 命令至 GREEN，再运行 `./mvnw -B verify` 全量回归。
- [ ] 1.3 验收与收尾：确认 `/api/v1/meta` 仍不暴露 key/base-url；用 Playwright 在真实服务上验证无 key 与临时假 key 两种状态的会话页徽标；记录证据、更新本任务清单并提交，完成后归档本 change。
