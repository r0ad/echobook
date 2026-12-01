## Context

`deepseek-v4-flash` 是推理型模型：响应里先有 `reasoning_content`，再有 `content`。`max_tokens` 同时限制两者；预算过小时 `content` 为空且 `finish_reason=length`。当前 `LlmReplyGenerator` 的预算是 200，实测 5 次里 2 次为空，于是静默回退。

## Decisions

- **D1 识别可恢复失败**：`OpenAiChatCompletionClient` 在空回复时抛 `AiUnavailableException("empty completion")`；生成器只对这一种消息重试，避免超时/4xx 被重复请求。
- **D2 预算分层**：追问首次 1000，重试 2000；记忆 1000；成稿保持 1200（已是 JSON 输出需要的预算）。
- **D3 日志最小化**：只记录链路、模型、异常类型与消息；不记录提示词、用户讲述、模型输出，避免把私人内容写进日志。
- **D4 不改回退行为**：所有失败仍返回确定性结果，前端仍能看到 `[降级]` / 规则抽取结果。

## Risks

- 重试会让偶发空回复的请求多一次调用（成本与延迟各约 +1 次）；仅空回复触发，可接受。
- 日志可能被误认为包含个人信息；D3 已限定字段。

## Alternatives considered

- 改用非推理模型：用户已指定 `deepseek-v4-flash`，不选。
- 只在客户端调高 max_tokens 不重试：仍会偶发空回复，且没有诊断信息。
