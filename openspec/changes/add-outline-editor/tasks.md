# Tasks

## 1. 目录修订规则与冲突保护

- [x] 1.1 先为 `OutlineServiceTest` 增加跨章移动、章内重排、空章、重复/遗漏/未知篇目、混合布局、旧客户端兼容、过期基础版本与匹配基础版本的失败/成功用例（`cd server && ./mvnw -q -pl eb-application -am -Dtest=OutlineServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`）。
- [x] 1.2 实现 `ErrorCode.OUTLINE_VERSION_CONFLICT`、`ChapterEdit.storyIds`、布局完整性与 `baseVersion` 校验，仅在校验通过后创建新版本（同上测试命令通过）。
- [x] 1.3 更新 `OutlineControllerTest` 与真实 HTTP `OutlineE2ETest`：PUT 提交基础版本和篇目布局，校验响应、旧版本保持、冲突 409 `EB-40904` 与校验失败不落版本（`cd server && ./mvnw -q -pl eb-bootstrap -am -Dtest=OutlineE2ETest -Dsurefire.failIfNoSpecifiedTests=false test`）。

## 2. 编排台交互

- [x] 2.1 先新增 `app/src/lib/outlineDraft.test.ts` 覆盖草稿构造、章与篇目移动、同章前后方向、跨章插入、越界无操作、标题校验与摘录格式，运行失败（`cd app && ./node_modules/.bin/vitest.cmd run src/lib/outlineDraft.test.ts`）。
- [x] 2.2 实现 `outlineDraft.ts` 与 `OutlineView.vue`：显示讲述摘录、拖拽插入/追加、上移下移、目标章下拉、保存携带基础版本和布局、冲突保留草稿（测试、类型检查、构建通过：`cd app && ./node_modules/.bin/vitest.cmd run && ./node_modules/.bin/vue-tsc.cmd --noEmit && ./node_modules/.bin/vite.cmd build`）。

## 3. 真实浏览器验收与交付

- [x] 3.1 启动隔离后端口服务，用 Edge 真实浏览器走建书→两主题讲述→生成目录→改名/重排章→跨章拖动并按按钮精调篇目→保存 v2→刷新仍保留→撤销冲突不覆盖→旧版仍可读；保存可重复运行的 `app/e2e/desktop/outline-organizer.spec.ts` 并实测通过。
- [x] 3.2 后端全量 verify、前端测试/类型检查/构建与 OpenSpec 严格校验通过，更新任务、文档与 Timeline，分支提交且不合并。
