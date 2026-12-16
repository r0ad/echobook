# Tasks

## 1. 邀请领域与持久化

- [x] 1.1 新增 `GuestCaptureInvite`、仓储接口、JDBC 实现与 V8 迁移，测试摘要唯一和过期时间可读（`cd server && ./mvnw -q -pl eb-infrastructure -am -Dtest=JdbcGuestCaptureInviteRepositoryTest -Dsurefire.failIfNoSpecifiedTests=false test`）。

## 2. 邀请生成、公开读取与受控提交

- [x] 2.1 先补 `GuestCaptureServiceTest`：所有者创建、非所有者/非成员拒绝、30 天有效期、只存摘要、过期/伪造统一失效、20/5000 字边界、成功保存来源邀请与重复提交（`cd server && ./mvnw -q -pl eb-application -am -Dtest=GuestCaptureServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`）。
- [x] 2.2 实现 `GuestCaptureService`、公开/管理控制器及安全白名单，使服务与控制器测试通过（`cd server && ./mvnw -q -pl eb-bootstrap -am -Dtest=GuestCaptureHttpTest -Dsurefire.failIfNoSpecifiedTests=false test`）。
- [x] 2.3 真实 HTTP 集成覆盖未登录生成 401、非所有者 403、所有者 201、匿名只读书标题、匿名提交后成员可读、非法令牌不落库与数据库仅存哈希（同上集成测试通过）。

## 3. 免登录轻入口界面

- [x] 3.1 增加前端 API 方法、公开路由与 `GuestCaptureView.vue`，书页所有者增加生成与复制邀请入口；新增文字校验/字数辅助单测（`cd app && ./node_modules/.bin/vitest.cmd run`）。
- [x] 3.2 Edge 真实浏览器 E2E：所有者生成链接→全新未登录页面无需登录即可看到书标题→提交讲述→书内出现该草稿；伪造链接显示不可用且无输入框（`app/e2e/desktop/guest-capture.spec.ts`，隔离端口 18086/15176，1 passed）。

## 4. 验证与交付

- [x] 4.1 后端全量 `mvnw -B verify`（302 tests，BUILD SUCCESS）、前端测试 32 passed/类型检查/生产构建、OpenSpec strict 校验通过，更新任务与 Timeline 并提交分支，不合并。
