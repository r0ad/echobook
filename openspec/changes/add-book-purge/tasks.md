# Tasks

## 已完成的书籍生命周期基础

- [x] 1.1 所有者删除书籍，其他成员与陌生人被拒绝；后端集成测试覆盖。
- [x] 1.2 回收站、恢复与到期清理；真实数据库与 HTTP 测试覆盖。
- [x] 1.3 前端按角色隐藏删除入口，保留服务端强制鉴权。

## 可携带档案包

- [x] 2.1 在 `ApiIntegrationTest` 添加失败测试：成员下载 ZIP 包含照片字节与安全清单，空照片有效，陌生人/匿名不可下载。
- [x] 2.2 实现 `BookArchiveService` 与 `/archive` 流式端点，校验资产完整性并过滤内部字段。
- [x] 2.3 前端切换到档案包下载并更新可见文案与失败提示，运行类型检查和构建。
- [x] 2.4 运行后端全量测试与前端检查，确认未修改旧 `/export` 契约并提交。

验证：`server/mvnw.cmd -B verify`；`app/node_modules/.bin/vue-tsc.cmd --noEmit`；`app/node_modules/.bin/vite.cmd build`；`openspec validate add-book-purge --strict`。
