# 接入真实 AI

## Why

当前 AI 能力仍是确定性占位：会话追问由 `StubReplyGenerator` 生成、成稿由 `StubDraftGenerator`
重排原句、记忆由 `RuleBasedMemoryExtractor` 规则抽取。用户明确指出「项目没有接入 AI」。
`AiProperties` 与 `OpenAiReplyGenerator` 已存在，但只覆盖追问，且未在无 key 之外的失败场景
形成可验证的降级约定；成稿与记忆还没有 LLM 实现。

## What Changes

- 新增统一的 OpenAI 兼容 chat 客户端（`ChatCompletionClient`），超时、HTTP 错误、空回复统一抛
  `AiUnavailableException`，不把供应商细节泄给上层。
- 会话追问：`LlmReplyGenerator` 走真实模型，失败/超时回退既有 `StubReplyGenerator`（保留 `[降级]` 前缀）。
- 引用优先成稿：`LlmDraftGenerator` 要求模型只整理不创作，输出逐字 `sourceQuote`；服务端逐段校验
  quote 必须是讲述原文子串，坏段丢弃；全坏或调用失败回退 `StubDraftGenerator`，不落空稿。
- 记忆抽取：`LlmMemoryExtractor` 只抽 PERSON/PLACE/EVENT/QUESTION，quote 必须逐字；坏候选丢弃；
  调用失败回退 `RuleBasedMemoryExtractor`。
- 真实 LLM 冒烟：新增 `@Tag("real-llm")` 全链用例，覆盖追问、成稿、记忆三条链路；缺 key 明确 skip。
- 文档：`docs/05` 补实现进度，README/AGENTS/ROADMAP 更新「AI 已接入、无 key 降级」。

## Impact

- 代码：`eb-infrastructure`（ai 包、配置）、`eb-bootstrap`（冒烟测试）、`app` 无改动。
- 规格：新增 capability `provider` 的增量；`conversation/draft/memory` 的行为契约不变。
- 依赖：沿用现有 Spring `RestClient` 与 Jackson，不新增第三方库。
- 配置：沿用 `echobook.ai.*`（base-url/api-key/model/timeout/enabled），文档补 `ECHOBOOK_AI_*` 映射。

## Non-goals

- 不做供应商智能路由、多模型投票、流式 token 级输出（仍是非流式一次返回）。
- 不让 LLM 直接写库：所有事实仍须经过 quote 校验与既有 pending/确认流程。
- 不把密钥写入仓库；冒烟测试只读环境变量或根 `.env`（gitignored）。
