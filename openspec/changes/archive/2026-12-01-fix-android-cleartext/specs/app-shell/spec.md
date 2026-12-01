# app-shell — Android debug 明文 HTTP

## ADDED Requirements

### Requirement: debug 构建允许访问明文 HTTP 后端

Android debug 变体 SHALL 允许 cleartext HTTP，以便模拟器/真机连接本地开发后端。

#### Scenario: 模拟器连接 10.0.2.2

- **WHEN** debug APK 在模拟器中启动，后端地址为 `http://10.0.2.2:18080`
- **THEN** 书架加载 `GET /api/v1/books` 成功，不出现 `Failed to fetch`
- **AND** 页面能显示 dev-lite 种子书《我的一生》

#### Scenario: release 不放开明文

- **WHEN** 构建 release 变体
- **THEN** 不包含 debug 源集的 cleartext 声明，仍按 Android 默认（禁止明文）
