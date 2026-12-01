# add-auth 设计

## 上下文

- 现有 `CurrentUserResolver` 从 `X-Demo-User` 取邮箱，查 `eb_user`；所有 Controller 用它拿 `User.id()`。
- 既有权限逻辑在各 Service 里做 `books.isMember(bookId, userId)`，用户 id 一旦真实，隔离自动生效。
- 技术栈：Java 17 / Spring Boot 3.5.16 / Spring JDBC / Flyway / H2(dev-lite) / MariaDB(生产)。

## 决策

### D1 JWT：HS256 + jjwt 0.12.6

- 依赖：`io.jsonwebtoken:jjwt-api`、`jjwt-impl`、`jjwt-jackson`（Apache-2.0）。
- 密钥：`echobook.auth.jwt-secret`（≥32 字节）；dev-lite 在 `application.yml` 给开发默认值，生产必须由 `ECHOBOOK_JWT_SECRET` 注入。
- Claims：`sub`=userId、`email`、`iat`、`exp`；TTL `echobook.auth.token-ttl` 默认 7 天。
- 选择理由：无状态、跨端一致、无需服务端会话表；代价是登出不能立即撤销（P1 接受，见 spec）。

### D2 密码：BCrypt（spring-security-crypto）

- 依赖：`org.springframework.security:spring-security-crypto`（版本由 Boot BOM 管）。
- `BCryptPasswordEncoder` cost 10；密码长度 8–72（BCrypt 上限 72 字节，先按 UTF-8 字节校验）。
- 不明文、不双向加密；日志与响应不出现密码字段。

### D3 领域与端口

- `domain/auth`：
  - `PasswordHash(String value)` 值对象（非空）；
  - `PasswordHasher { String hash(String raw); boolean matches(String raw, String hash); }`；
  - `TokenService { IssuedToken issue(User user); VerifiedToken verify(String token); }`；
  - `IssuedToken(String token, Instant expiresAt)`、`VerifiedToken(String userId, String email)`；
  - `AuthRepository` 复用 `UserRepository`，新增 `findByEmail` 已有、`save` 扩为带 hash。
- `application/auth/AuthService(UserRepository, PasswordHasher, TokenService, Clock)`：
  - `register(email, password, displayName)`：归一化邮箱（trim+小写）、校验、查重、hash、保存、签发；
  - `login(email, password)`：查用户、matches、签发；失败统一 `UNAUTHENTICATED`；
  - 失败信息不区分“邮箱不存在/密码错”。

### D4 迁移与仓储

- V6：`ALTER TABLE eb_user ADD COLUMN password_hash VARCHAR(100)`；存量行允许 NULL，但登录时 NULL 一律失败（不可登录）。
- `JdbcUserRepository.save` 写 `password_hash`；`User` 增加 `passwordHash` 字段（可空）。
- dev-lite 种子：demo 用户若不存在则创建，密码 `demo1234` 的 BCrypt 哈希；若已存在但 hash 为空则补齐。

### D5 鉴权过滤器

- `JwtAuthenticationFilter extends OncePerRequestFilter`，注册在 `RequestIdFilter` 之后。
- 公开路径：`/api/v1/auth/register`、`/api/v1/auth/login`、`/api/v1/meta`、`/actuator/health`、`/error`。
- 其余：读 `Authorization: Bearer <token>`；解析成功把 `userId` 写入 `RequestContext`；失败直接写 `401 EB-40102` JSON（信封 + requestId），不进入 Controller。
- `CurrentUserResolver` 改为只读 `RequestContext.userId()` 并查库；**删除 X-Demo-User 分支**。

### D6 登出

- `POST /api/v1/auth/logout` 返回 204；服务端不维护黑名单（P1）。前端清 token、清 store、跳登录。

### D7 前端

- `src/stores/auth.ts`：`token`（localStorage key `echobook.token`）、`user`、`login/register/logout/loadMe`。
- `src/views/LoginView.vue`：登录/注册切换、错误提示、演示账号提示（仅开发构建显示）。
- 路由守卫：无 token 且目标非 `/login` → 跳 `/login?next=...`；有 token 访问 `/login` → 回首页。
- `client.ts`：请求自动加 `Authorization`；任意 401 → 清 token + 跳登录（避免循环，登录请求本身除外）。
- 服务器地址设置与 auth 独立：地址改后重新校验 token（`/auth/me`）。

### D8 测试

- 后端：`AuthServiceTest`、`JwtTokenServiceTest`、`AuthControllerTest`（standalone MockMvc）、`AuthE2ETest`（注册→登录→访问→隔离→伪造头无效）。
- 既有 E2E（Api/Conversation/Memory/Draft/Outline/Preview/FullChain）加 `TestAuth` 帮助类：注册或登录 → 返回 `Authorization` 头。
- 前端：`auth` store 单测、登录页组件测试；Playwright 全链改为先登录（演示账号），并新增“未登录跳转/注册后进入书架”。

## 风险

- 改 `User` record 签名会波及大量测试构造；用重载工厂 `User.of(...)` 降低改动面。
- JWT 密钥默认值进仓库仅限 dev-lite；生产漏配应启动失败（`@Value` 无默认 + 文档）。
- 现有 E2E 全部依赖 demo 用户；种子必须在注册/登录前完成。

## 迁移

1. 先合 V6 + 仓储 + 端口（旧接口仍可用）。
2. 再切 resolver 与过滤器，同批改测试。
3. 最后前端登录页与 E2E。
