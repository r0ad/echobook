# delta for app-shell

## ADDED Requirements

### Requirement: 会话页显示 AI 状态

系统 SHALL 在会话页显示当前 AI 模式：配置了可用端点时显示「AI 已接入 · <model>」，未配置时显示「AI 未配置 · 本地回复」。

#### Scenario: 未配置 key

- **WHEN** 后端未配置 `echobook.ai.api-key`
- **THEN** `/api/v1/meta` 返回 `ai.mode=stub`
- **AND** 会话页显示「AI 未配置 · 本地回复」

#### Scenario: 已配置 key

- **WHEN** 后端配置了 key 与 base-url
- **THEN** `/api/v1/meta` 返回 `ai.mode=llm` 与 `ai.model`
- **AND** 会话页显示「AI 已接入 · <model>」

#### Scenario: 状态请求失败

- **WHEN** `/api/v1/meta` 请求失败或字段缺失
- **THEN** 会话页不显示状态，不阻塞会话输入与 SSE

### Requirement: meta 不泄露密钥

系统 MUST NOT 在 `/api/v1/meta` 返回 API key、base-url 或任何凭据。

#### Scenario: 未登录访问 meta

- **WHEN** 任意客户端请求 `/api/v1/meta`
- **THEN** 响应只含 app/version/profile/java/capabilities/ai，不含 key
