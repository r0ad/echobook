# auth Specification

## Purpose

TBD - created by archiving change add-auth. Update Purpose after archive.

## Requirements

### Requirement: 邮箱注册

系统 SHALL 允许用邮箱、密码与显示名注册账号，成功后直接返回登录态。

#### Scenario: 注册成功

- **WHEN** 访客提交未注册的邮箱、8–72 位密码与显示名
- **THEN** 返回 201、JWT 与用户信息（id / email / displayName）
- **AND** 响应与后续请求中都不出现密码或密码哈希

#### Scenario: 邮箱已存在

- **WHEN** 用已注册邮箱再次注册
- **THEN** 返回 409、错误码 `EB-40901`
- **AND** 不创建第二个账号、不泄露该账号的其他信息

#### Scenario: 输入不合法

- **WHEN** 邮箱格式错误、密码短于 8 位或长于 72 位、显示名为空
- **THEN** 返回 400、错误码 `EB-40001`

### Requirement: 登录与登出

系统 SHALL 校验邮箱与密码并签发 JWT；登出由客户端丢弃 token。

#### Scenario: 登录成功

- **WHEN** 已注册用户提交正确邮箱与密码
- **THEN** 返回 200、JWT 与用户信息

#### Scenario: 密码错误

- **WHEN** 邮箱存在但密码错误，或邮箱不存在
- **THEN** 返回 401、错误码 `EB-40101`，两种情况的响应不可区分

#### Scenario: 登出

- **WHEN** 已登录用户调用 `POST /api/v1/auth/logout`
- **THEN** 返回 204；客户端清除本地 token
- **AND** P1 不做服务端 token 撤销，token 在有效期内仍可解析

### Requirement: 受保护接口要求 Bearer Token

除注册、登录、健康检查与元信息外，所有接口 SHALL 要求有效 JWT。

#### Scenario: 缺少 token

- **WHEN** 未带 `Authorization` 访问 `/api/v1/books`
- **THEN** 返回 401、错误码 `EB-40102`

#### Scenario: token 无效或过期

- **WHEN** 携带签名错误或已过期的 token
- **THEN** 返回 401、`EB-40102`，且不执行任何业务逻辑

#### Scenario: 演示账号

- **WHEN** 用 `demo@echobook.local / demo1234` 登录
- **THEN** 登录成功，能看到 dev-lite 种子书《我的一生》

### Requirement: 用户数据隔离

系统 SHALL 以 token 中的用户身份做书级权限判断，不得信任请求头里的身份。

#### Scenario: 访问他人书籍

- **WHEN** 用户 A 用有效 token 请求用户 B 的书或书内资源
- **THEN** 返回 404、`EB-40401`（不暴露存在性）

#### Scenario: 伪造身份头

- **WHEN** 用户 A 在请求里附带 `X-Demo-User: <B 的邮箱>`
- **THEN** 服务端忽略该头，仍按 token 判定为 A

### Requirement: 前端登录态

前端 SHALL 提供登录/注册页，并在刷新后保持登录态。

#### Scenario: 刷新保持登录

- **WHEN** 已登录用户刷新页面
- **THEN** 仍处于登录态，请求自动携带 Bearer token

#### Scenario: token 失效

- **WHEN** 任意请求返回 401
- **THEN** 前端清除本地 token 并跳转登录页
- **AND** 不出现空白页或无限重试

#### Scenario: 未登录访问

- **WHEN** 未登录用户直接打开 `/books/xxx`
- **THEN** 被重定向到登录页，登录后回到原目标页

### Requirement: token 过期判定使用统一时间源

系统 SHALL 使用签发 token 时所用的同一时钟判定其是否过期；同一固定时钟内签发并在有效期内校验的 token，MUST 通过校验，不随真实系统日期漂移。

#### Scenario: 固定时钟下有效期内校验通过

- **WHEN** 以固定时钟签发有效期 7 天的 token，并在同一固定时钟加 1 天时校验
- **THEN** 校验通过，返回签发时的用户 id 与邮箱
- **AND** 结果不受运行当天真实日期影响

#### Scenario: 超过有效期的固定时钟校验失败

- **WHEN** 以固定时钟签发有效期 7 天的 token，并在同一固定时钟加 8 天时校验
- **THEN** 返回 `EB-40102`，不执行任何业务逻辑
