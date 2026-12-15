## MODIFIED Requirements

### Requirement: 会话页显示 AI 状态

系统 SHALL 在会话页显示当前 AI 模式：后端 AI 运行时可用时显示「AI 已接入 · <model>」，不可用时显示「AI 未配置 · 本地回复」。页面显示的状态 SHALL 与实际生成器装配同源，不得出现实际调用真实 LLM 而页面显示未配置（或相反）的情况。

#### Scenario: 未配置 key

- **WHEN** 后端未配置 `echobook.ai.api-key`，或 key 为空/仅空白，或 `echobook.ai.base-url` 被显式配置为空，或 `echobook.ai.enabled=false`
- **THEN** `/api/v1/meta` 返回 `ai.mode=stub`
- **AND** 会话页显示「AI 未配置 · 本地回复」

#### Scenario: 已配置 key

- **WHEN** 后端启用 AI 且 `echobook.ai.api-key` 非空白，且 `echobook.ai.base-url` 为非空（显式配置或使用默认端点）
- **THEN** `/api/v1/meta` 返回 `ai.mode=llm` 与当前生效的 `ai.model`
- **AND** 会话页显示「AI 已接入 · <model>」

#### Scenario: 状态请求失败

- **WHEN** `/api/v1/meta` 请求失败或字段缺失
- **THEN** 会话页不显示状态，不阻塞会话输入与 SSE

## ADDED Requirements

### Requirement: AI 状态与运行时装配同源

系统 SHALL 使用与生成器装配相同的判定来确定 `/api/v1/meta` 的 `ai.mode`；只配置了 key 且使用默认端点时，状态 SHALL 为 `llm`，不得误报为 `stub`。

#### Scenario: 只配置 key 并使用默认端点

- **WHEN** 后端只配置了非空白的 `echobook.ai.api-key`，未显式配置 `echobook.ai.base-url`
- **THEN** 运行时实际装配真实 LLM 生成器
- **AND** `/api/v1/meta` 返回 `ai.mode=llm`，而不是 `stub`
