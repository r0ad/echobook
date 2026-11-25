# platform-foundation Delta — CORS 放行

## ADDED Requirements

### Requirement: 受信桌面来源可跨源调用 API

系统 SHALL 对配置在允许列表中的来源返回 CORS 响应头；不在列表中的来源不得获得放行头。允许列表必须可通过配置覆盖。

#### Scenario: 受信来源预检通过

- **WHEN** 客户端以 `Origin: http://tauri.localhost` 发起 `OPTIONS /api/v1/books`
- **THEN** 响应状态为 200 或 204
- **AND** `Access-Control-Allow-Origin` 为该来源
- **AND** `Access-Control-Allow-Methods` 含 `GET, POST, OPTIONS`

#### Scenario: 响应头可被前端读取

- **WHEN** 受信来源发起请求并收到响应
- **THEN** `Access-Control-Expose-Headers` 含 `X-Request-Id` 与 `X-Preview-Pages`

#### Scenario: 未受信来源不放行

- **WHEN** 客户端以 `Origin: https://evil.example` 发起请求
- **THEN** 响应不带 `Access-Control-Allow-Origin`
