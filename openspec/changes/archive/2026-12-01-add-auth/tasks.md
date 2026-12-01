# add-auth 任务

## 1. 领域与应用

- [x] 1.1 `domain/auth`：`PasswordHash`、`PasswordHasher`、`TokenService`、`IssuedToken`、`VerifiedToken`；`User` 增加可空 `passwordHash` 与兼容工厂；单测覆盖值对象与工厂校验。
  验证：`cd server && ./mvnw -B -pl eb-domain test`
- [x] 1.2 `AuthService`：注册（归一化/校验/查重/哈希/签发）、登录（统一失败）；单测覆盖成功、重复邮箱、弱密码、错误密码、邮箱不存在、大小写归一。
  验证：`cd server && ./mvnw -B -pl eb-application -am test`

## 2. 基础设施

- [x] 2.1 Flyway V6 + `JdbcUserRepository` 写 `password_hash`；种子 demo 账号补哈希；仓储测试覆盖保存/读取/旧行 NULL。
  验证：`cd server && ./mvnw -B -pl eb-infrastructure -am test`
- [x] 2.2 `BCryptPasswordHasher` + `JjwtTokenService`（HS256、7 天、错误/过期 token）；单测覆盖哈希匹配、签发/验证、篡改、过期。
  验证同上

## 3. 接口与替换占位

- [x] 3.1 `AuthController`（register/login/logout/me）+ `JwtAuthenticationFilter` + `CurrentUserResolver` 改 token + 公开路径白名单；`AuthControllerTest` 覆盖 201/409/400/401/204/me。
  验证：`cd server && ./mvnw -B -pl eb-presentation -am test`
- [x] 3.2 既有 E2E 全部改登录（`TestAuth` 帮助类）；新增 `AuthE2ETest`（注册→登录→建书→隔离→伪造 X-Demo-User 无效）。
  验证：`cd server && ./mvnw -B verify`

## 4. 前端

- [x] 4.1 `stores/auth.ts`、`LoginView.vue`、路由守卫、`client.ts` 自动 Bearer 与 401 处理、顶栏用户菜单/登出；单测 + `vue-tsc` + build。
  验证：`cd app && pnpm test && pnpm build`
- [x] 4.2 Playwright：登录页、注册后进入书架、未登录跳转、全链先登录；服务器地址用例带 token。
  验证：`cd app && pnpm e2e`

## 5. 收尾

- [x] 5.1 文档：README/AGENTS/ROADMAP + app/README 登录说明与演示账号；`docs/04` 增认证接口与表变更。
  验证：`python scripts/check_links.py`
- [x] 5.2 全量验证：`./mvnw -B verify`、`pnpm test/build/e2e`、links、compose、`openspec validate add-auth --strict`。
- [x] 5.3 `--no-ff` 合并 main、删 worktree、勾选本文件、签出 main、汇报。
