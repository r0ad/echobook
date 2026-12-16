## 1. 账号注销与恢复（auth）

- [x] 1.1 扩展领域用户状态、30 天到期计算与数据库迁移，补领域及仓储测试（`cd server && ./mvnw -B -pl eb-domain,eb-infrastructure -am test`）。
- [x] 1.2 实现申请注销、待注销阻止登录、冷静期恢复与旧令牌失效，新增接口/服务/过滤器测试（`cd server && ./mvnw -B -pl eb-application,eb-presentation -am test`）。
- [x] 1.3 实现到期账号清理、照片文件删除和定时任务，真实数据库测试覆盖拥有书、协作书、无关联用户书（`cd server && ./mvnw -B -pl eb-infrastructure,eb-bootstrap -am test`）。

## 2. 界面与验收

- [ ] 2.1 前端 API/auth store 与账号注销对话框、待注销恢复表单及单元测试（`cd app && node_modules/.bin/vitest.cmd run`）。
- [ ] 2.2 Web 构建及带真实后端的 Edge E2E 覆盖注册→注销→正确密码撤销→恢复→页面仍可访问，运行 TypeScript 检查（`cd app && node_modules/.bin/vue-tsc.cmd --noEmit`）。
- [ ] 2.3 全量后端验证、OpenSpec 严格校验与文档同步（`cd server && ./mvnw -B verify`；`openspec validate add-account-deletion --strict`；`python scripts/check_links.py`）。
