# Design

## D1 meta 读环境变量，不注入基础设施 Bean

`MetaController` 只依赖 `Environment`，避免 presentation 模块依赖 infrastructure 的 `AiProperties`（ArchUnit 约束）。判断规则与 `AiProperties.usable()` 保持一致：`echobook.ai.enabled=true` 且 key、base-url 都非空 → `llm`，否则 `stub`。

## D2 响应形状

```json
"ai": { "mode": "llm", "model": "deepseek-v4-flash" }
```

不含 key、base-url。`model` 在 stub 模式也返回，便于 UI 显示「本地回复」时附带说明。

## D3 前端只在会话页取

`ConversationView` `onMounted` 调 `api.meta()`，失败静默；用一个 `el-tag` + `el-tooltip` 展示，类名 `.ai-status` 供 E2E 定位。不放进 AppShell，避免每个页面刷新 meta，也避免视觉基线变化。

## D4 测试策略

- 服务端：`ApiIntegrationTest` 断言 meta 的 `ai.mode=stub`、`ai.model` 非空、响应无 `apiKey`。
- 前端：`client.test.ts` 断言 meta 解析。
- E2E：`e2e/desktop/ai-status.spec.ts` 真实后端（test profile 无 key）+ 建书进入会话，断言 `.ai-status` 可见且含「本地回复」。
