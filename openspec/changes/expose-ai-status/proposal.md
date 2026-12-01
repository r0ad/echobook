# Expose AI status to the app

## Why

无 key 时后端静默走 stub，界面看不出来「现在是 AI 在回答，还是本地模板在回答」。这类失败要让用户看得见：否则用户会以为模型答得差。

## What Changes

- `/api/v1/meta` 增加 `ai` 字段：`mode`（`llm` / `stub`）与 `model`；绝不返回 key。
- 会话页顶部显示 AI 状态：`AI 已接入 · <model>` 或 `AI 未配置 · 本地回复`，带说明 tooltip。
- 状态获取失败不阻塞会话，静默隐藏。

## Non-goals

- 不做模型切换 UI、不做计费/额度展示。
- 不在每条回复上加 `[降级]` 文案（已有服务端标记保留，不改变协议）。

## Impact

- server：`MetaController`
- app：`api/types.ts`、`api/client.ts`、`ConversationView.vue`
- 测试：`ApiIntegrationTest`、`ConversationView` 相关 E2E
