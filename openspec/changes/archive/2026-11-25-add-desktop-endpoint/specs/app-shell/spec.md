# app-shell Delta — 桌面端后端地址

## ADDED Requirements

### Requirement: 桌面应用可在运行期设置后端地址

系统 SHALL 允许用户在桌面应用中查看、修改和清除后端地址；保存后，后续所有 API 请求使用新地址，无需重启或刷新。

#### Scenario: 设置地址后请求命中新服务

- **WHEN** 用户在「服务器」中填入 `http://127.0.0.1:18080` 并保存
- **THEN** 书架请求发往 `http://127.0.0.1:18080/api/v1/books`
- **AND** 地址写入 `localStorage`，重启应用后仍生效

#### Scenario: 清除地址回到开发代理

- **WHEN** 用户清除已保存的地址
- **THEN** 请求回到相对路径 `/api/v1/...`（开发模式由 Vite 代理转发）
- **AND** `localStorage` 中对应键被删除

#### Scenario: 非法地址不保存

- **WHEN** 用户填入 `not-a-url` 或 `ftp://x` 并保存
- **THEN** 界面提示「地址需要以 http:// 或 https:// 开头」
- **AND** `localStorage` 保持原值不变
