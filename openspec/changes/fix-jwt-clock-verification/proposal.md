# Proposal

## Why

`AuthAdaptersTest.jwtRoundTripAndRejectsTampering` 从 2026-12-09 起必然失败：测试用固定时钟 2026-12-01 签发 7 天有效期的 token，而 JWT 校验使用系统时钟判定过期，今天（2026-12-10）已超出有效期，`./mvnw -B verify` 因此中断。根因是签发与校验没有使用同一个时间源，测试结果会随真实日历漂移。

本次只修这一处测试时间炸弹；运行态 `DEEPSEEK_API_KEY` 接入与 `/api/v1/meta` 状态判定不在本次范围内。改动集中在一个类且根因明确，无需单独的设计讨论文档（brainstorming）。

## What Changes

- JWT 校验 SHALL 使用创建 token 服务时注入的同一时钟判定过期；生产仍注入系统时钟，对外行为不变。
- 新增固定时钟回归测试：同一固定时钟签发并在有效期内校验必须通过，超出有效期必须拒绝，且与真实日期无关。
- 不修改 API、错误码、TTL、前端与部署配置。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `auth`: 新增「token 过期判定使用统一时间源」要求。

## Impact

- 代码：`server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/auth/JjwtTokenService.java`
- 测试：`server/eb-infrastructure/src/test/java/io/r0ad/echobook/infrastructure/auth/AuthAdaptersTest.java`
- 无接口、数据库、依赖或配置变更。
