# Tasks

## 1. 撤销状态与仓储

- [x] 1.1 先为内存仓储与 JDBC 仓储测试补充撤销、有效列表、过期过滤、跨书不可撤销和摘要查找忽略已撤销邀请的失败用例（`cd server && ./mvnw.cmd -q -pl eb-infrastructure -am -Dtest=JdbcGuestCaptureInviteRepositoryTest -Dsurefire.failIfNoSpecifiedTests=false test`）。
- [x] 1.2 增加 V9 撤销时间迁移、邀请摘要视图与仓储方法，使仓储测试和既有服务测试通过（同一仓储测试命令）。

## 2. 所有者管理 API

- [x] 2.1 先补服务测试：所有者查看仅返回该书有效摘要、成员与非成员拒绝、跨书不可撤销、撤销后公开解析与提交统一失效且已有讲述保留（`cd server && ./mvnw.cmd -q -pl eb-application -am -Dtest=GuestCaptureServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`）。
- [x] 2.2 实现服务、控制器 GET/DELETE 与配置装配，更新 HTTP 集成测试覆盖 401/403/404、204、匿名读取与提交失效、跨书不泄露且响应绝不含令牌或摘要（`cd server && ./mvnw.cmd -q -pl eb-bootstrap -am -Dtest=GuestCaptureHttpTest -Dsurefire.failIfNoSpecifiedTests=false test`）。

## 3. 书页邀请管理与回归

- [x] 3.1 前端 API、类型与时间格式化辅助函数落测，再接入书页所有者有效邀请列表、撤销确认与失败提示；生成后刷新列表（`cd app && ./node_modules/.bin/vitest.cmd run && ./node_modules/.bin/vue-tsc.cmd --noEmit && ./node_modules/.bin/vite.cmd build`）。
- [x] 3.2 扩展 Edge E2E：生成两条邀请、列表显示两条、撤销一条后旧阅读页加载即失效且无法提交、另一条仍可用、刷新后仅剩一条且书内已收讲述保留（隔离端口运行 `node_modules/.bin/playwright.cmd test -c playwright.guest.tmp.cjs`）。

## 4. 全量验证与交付

- [x] 4.1 后端全量 verify、前端测试/类型检查/构建、OpenSpec strict 校验通过；勾选任务、记录设计偏离、Timeline 落账并提交变更分支，不合并或推送。
