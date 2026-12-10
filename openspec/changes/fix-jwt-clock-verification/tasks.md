# Tasks

## 1. 修复与回归

- [x] 1.1 在 `AuthAdaptersTest` 新增固定时钟回归用例（同一固定时钟签发后 +1 天校验通过、+8 天返回 `EB-40102`）；运行 `cd server && ./mvnw -B -pl eb-infrastructure -am -Dtest=AuthAdaptersTest -Dsurefire.failIfNoSpecifiedTests=false test` 确认新用例失败（RED）
- [x] 1.2 在 `JjwtTokenService.verify()` 的解析器注入服务的 `Clock`；重跑 1.1 的命令，全部用例通过（GREEN）
- [x] 1.3 运行 `cd server && ./mvnw -B verify`，确认全量通过（预期 201 条：原 199 + 新增 2）
- [ ] 1.4 提交：`fix(auth): fix-jwt-clock-verification 1.2 JWT 校验使用注入时钟`

## Workflow follow-up

- 评审通过后按项目流程合并并归档 change。
