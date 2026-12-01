# provider Specification

## Purpose

TBD - created by archiving change integrate-ai. Update Purpose after archive.

## Requirements

### Requirement: 会话追问使用真实模型并保留降级

当 AI 端点已配置（key 非空、enabled=true）时，会话追问 SHALL 调用真实模型生成一个问题；
模型超时、HTTP 失败、空回复或返回内容不可用时，系统 SHALL 返回以 `[降级]` 开头的兜底问题，
消息仍正常落库，接口不返回 5xx。

#### Scenario: 有 key 时走真实模型

- **WHEN** 讲述者发送一条消息且 AI 端点可用
- **THEN** 助手回复不是以 `[降级]` 开头
- **AND** 回复只包含一个问题，且引用最近讲述中的至少 2 个连续字符或使用通用提问

#### Scenario: 模型不可用时降级

- **WHEN** AI 端点超时或返回错误
- **THEN** 助手回复以 `[降级]` 开头且仍被保存
- **AND** 接口状态码为 200

### Requirement: 成稿只整理不创作，逐段校验逐字出处

成稿生成 SHALL 只使用讲述原文中出现的语句，每段必须带 `sourceQuote`；服务端 SHALL 校验
`sourceQuote` 是原文的连续子串，不满足的段落丢弃；全部段落不满足或模型调用失败时，
SHALL 回退确定性成稿器，而不是返回空稿或 5xx。

#### Scenario: 模型编造内容被丢弃

- **WHEN** 模型返回的一段 quote 不在讲述原文中
- **THEN** 该段不进入成稿
- **AND** 其余合法段落仍保存

#### Scenario: 全部不可用时回退

- **WHEN** 模型返回的段落全部没有合法出处，或调用失败
- **THEN** 系统使用确定性成稿器生成可回溯的版本，并正常返回

### Requirement: 记忆抽取必须带逐字出处并支持回退

记忆抽取 SHALL 只产生 PERSON/PLACE/EVENT/QUESTION 四类候选，每条必须带讲述原文中的逐字
`quote`；不在原文中的候选 SHALL 被丢弃。模型失败时 SHALL 回退确定性规则抽取，不阻塞讲述保存。

#### Scenario: 候选出处校验

- **WHEN** 模型返回一条 quote 不在原文中的候选
- **THEN** 该候选不落库
- **AND** 其余合法候选仍保存为 pending

### Requirement: 真实 LLM 冒烟可复跑

仓库 SHALL 提供 `@Tag("real-llm")` 的冒烟测试，覆盖会话追问、成稿、记忆抽取三条链路；
缺少 API key 时测试 SHALL 明确 skip，不使常规 `mvn verify` 失败。

#### Scenario: 有 key 时冒烟通过

- **WHEN** 环境提供 `DEEPSEEK_API_KEY` 或根 `.env` 的 `ECHOBOOK_LLM_API_KEY`
- **THEN** 三条链路各产生一次真实调用并通过断言

### Requirement: 无 key 时全链路不依赖网络

未配置 key 或 `enabled=false` 时，系统 SHALL 使用确定性实现，既有 HTTP E2E 不得因缺少网络或
模型而失败。

#### Scenario: 默认测试环境

- **WHEN** 测试 profile 未配置 AI key
- **THEN** 全链 E2E 仍通过，且不发起外网请求
