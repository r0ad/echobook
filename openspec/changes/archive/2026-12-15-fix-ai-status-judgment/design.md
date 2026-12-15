# Design

## Context

- `ApplicationConfig` 用 `AiProperties.usable()` 在三类生成器中二选一：真实 LLM 或确定性 Stub；`AiProperties.baseUrl` 默认 `https://api.deepseek.com/v1`，`apiKey` 默认空串，`enabled` 默认 true。
- `MetaController` 位于 `eb-presentation`，只依赖 `Environment`，自行读取 `echobook.ai.*` 原始属性：对 key 的 `!isBlank()` 判断与 `AiProperties` 一致，但未显式配置 `base-url` 时取默认值 `""`，而 `AiProperties.baseUrl` 默认 `https://api.deepseek.com/v1`；因此只配置非空白 key 且未显式配置 `base-url` 时，实际装配 LLM 而状态误报 `stub`。
- 运行中实例（2026-12-15 16:25）启动参数只有 `--server.port=18080`，仓库无 `.env`，`/api/v1/meta` 返回 `mode=stub`，该实例当前确实使用本地模板；但判定逻辑本身存在上述错误，只配置 key 并使用默认端点时会误报。

## Decisions

- **D1 应用层端口承载同源状态**：在 `eb-application` 新增只读端口 `AiRuntimeStatus`（`boolean usable()`、`String model()`），`eb-infrastructure` 提供 `AiPropertiesRuntimeStatus` 适配器，直接委托 `AiProperties.usable()` 与 `AiProperties.getModel()`；`ApplicationConfig` 仍用同一个 `AiProperties` 装配生成器。
  - 备选 A：`MetaController` 直接注入 `AiProperties`。不选：`eb-presentation` 只依赖 `eb-application`，直接依赖基础设施会破坏模块边界，也正是之前复制逻辑的原因。
  - 备选 B：把 `AiProperties` 迁到 `eb-application`。不选：移动公共配置类会扩大改动面与影响测试上下文，对本次修复无必要。
- **D2 `MetaController` 只消费端口**：`ai.mode = status.usable() ? "llm" : "stub"`，`ai.model = status.model()`；`capabilities` 是否含 `"ai"` 也由同一个布尔值派生。`profile`、`app`、`version`、`java` 的现有输出不变，不返回 key/base-url。
- **D3 配置名称与 `.env` 加载不在本次范围**：实际配置契约是 `echobook.ai.*`（或对应环境变量 `ECHOBOOK_AI_*`）；`.env.example` 的 `ECHOBOOK_LLM_*` 命名与本地启动是否自动加载 `.env` 属于独立的配置接入问题，不在本次状态判定修复中顺手更改，避免引入配置加载行为变更。

## Test Strategy

- 先写失败的 `MetaLlmConfigurationIntegrationTest`（`@SpringBootTest`、`@ActiveProfiles("test")`、只设置 `echobook.ai.api-key=test-key`）：断言 `/api/v1/meta` 返回 `ai.mode=llm`、`ai.model=deepseek-v4-flash`、`capabilities` 含 `ai`，且上下文中 `ReplyGenerator` 为 `LlmReplyGenerator`。当前实现会在 `mode` 断言失败（`stub` ≠ `llm`），同时证明真实生成器已被装配。
- 既有 `ApiIntegrationTest.metaReturnsEnvelopeAndEchoesRequestId` 继续覆盖无 key → `stub`、不暴露 key。
- 适配器只做委托，不新增重复规则；运行 `./mvnw -B verify` 全量回归。
- 合并重启后，用 Playwright 实测会话页：无 key 显示「AI 未配置 · 本地回复」；临时以假 key（不出网发消息）启动时显示「AI 已接入 · deepseek-v4-flash」，随后恢复无 key 服务。

## Risks

- 新增端口与适配器 Bean 依赖扫描路径：适配器放 `io.r0ad.echobook.infrastructure.ai`（已被现有配置扫描），接口放 `io.r0ad.echobook.application.ai`，避免循环依赖。
- 不影响 LLM 调用与回退；测试中的 `LlmReplyGenerator` 只装配，不发网络请求。
