# add-auth：邮箱注册登录与用户隔离

## Why

当前所有接口靠 `X-Demo-User` 头识别用户，任何人改一个请求头就能读写别人的书；桌面/移动端也没有登录入口。这是上线前的硬阻断：数据隔离不是权限功能，而是底线。

## What Changes

- 新增邮箱 + 密码注册、登录、登出、当前用户接口（`/api/v1/auth/**`）。
- 密码用 BCrypt 哈希存储；登录签发 JWT（HS256，7 天），受保护接口要求 `Authorization: Bearer`。
- 移除 `X-Demo-User` 占位；演示账号 `demo@echobook.local / demo1234` 由 dev-lite 种子创建，其种子书仍归它所有。
- 前端新增登录页与登录态保持（localStorage token），请求自动带 Bearer，401 时清 token 回登录页。
- 现有 HTTP E2E 全部改为先登录再访问；新增注册/登录/隔离/前端会话的测试。

## Impact

- 受影响能力：`auth`（新增）、`app-shell`（登录页与会话）、`book-core`/`conversation`/`memory`/`draft`/`organization`/`book-render`（改为从 token 取用户）。
- 迁移：`eb_user` 增 `password_hash`（V6），种子账号补哈希。
- 不变：成员权限模型、书级 404 语义、演示种子书。
- 非目标（P1）：找回密码、邮箱验证、OAuth、refresh token、服务端 token 黑名单、管理员角色。
