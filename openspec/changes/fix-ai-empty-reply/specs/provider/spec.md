# provider delta

## ADDED Requirements

### Requirement: 追问在推理模型空回复时可恢复

系统 SHALL 在模型返回空 `content`（例如推理占满 token 预算）时，用更高预算重试一次；成功则返回真实问题，失败才回退确定性追问。

#### Scenario: 首次空回复后重试成功

- **WHEN** 模型首次响应 `content` 为空
- **THEN** 系统用 2000 token 预算再请求一次
- **AND** 第二次返回非空时，回复标记为模型生成，不带 `[降级]` 前缀

#### Scenario: 重试仍为空

- **WHEN** 第二次响应仍为空
- **THEN** 系统返回确定性追问并加 `[降级] ` 前缀
- **AND** 写一条 WARN 日志，包含模型名与失败原因，不含提示词与用户原文

### Requirement: AI 生成失败可诊断

系统 SHALL 在追问、成稿、记忆任一链路回退时写 WARN 日志，说明哪条链路、哪个模型、失败原因（异常类型与消息）。

#### Scenario: 记忆抽取回退

- **WHEN** 记忆抽取调用模型失败并退回规则抽取
- **THEN** 日志中出现 `memory extractor fallback` 与异常原因
- **AND** 返回给用户的结果与现有回退规则一致
