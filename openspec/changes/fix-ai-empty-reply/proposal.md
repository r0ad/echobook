## Why

真实 LLM 接入后，追问链路在 DeepSeek `deepseek-v4-flash` 上偶发静默降级：该模型先输出 `reasoning_content`，`max_tokens=200` 被推理过程占满时返回空 `content`（`finish_reason=length`），`LlmReplyGenerator` 直接回退 `[降级]`，日志没有任何失败原因。用户看到的就是「调用 AI 没有成功」。

## What Changes

- 追问生成：识别「空回复」这一可恢复失败，用更高预算重试一次（1000 → 2000）；仍失败才回退，并写 WARN 日志（模型、原因，不含提示词与用户原文）。
- 记忆抽取：预算 600 → 1000，同样补失败日志。
- 成稿生成：保持 1200 预算，补失败日志。
- 不改变回退语义、不改变 API、不改前端。

## Impact

- 受影响 capability：`provider`
- 代码：`server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/ai/LlmReplyGenerator.java`、`LlmMemoryExtractor.java`、`LlmDraftGenerator.java`
- 测试：生成器单测 + 真实 LLM 冒烟；不涉及数据库、接口契约与前端。
