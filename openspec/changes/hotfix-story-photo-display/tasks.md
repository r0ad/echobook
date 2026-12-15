# Tasks

## 1. 修复讲述照片上传后破图与刷新消失（HOTFIX）

> 事故：`讲述上传了图片看不到，讲述上传图片后也有点问题`。根因见 `design.md`。每个任务先写失败测试并实际运行看到失败（RED），再实现并运行通过（GREEN），完成后勾选并提交。

- [x] 1.1 后端新增成员专属的书内照片列表接口
  - Files: `server/eb-domain/src/main/java/io/r0ad/echobook/domain/asset/AssetRepository.java`、`server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/persistence/JdbcAssetRepository.java`、`server/eb-application/src/main/java/io/r0ad/echobook/application/asset/AssetService.java`、`server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/api/AssetController.java`、`server/eb-application/src/test/java/io/r0ad/echobook/application/asset/AssetServiceTest.java`、`server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/ApiIntegrationTest.java`
  - Interfaces: `AssetRepository.findByBookId(String bookId): List<Asset>`；`AssetService.listForMember(String bookId, String userId): List<Asset>`；`GET /api/v1/books/{bookId}/assets` 返回 `ApiResponse<List<Views.AssetView>>`，按上传时间倒序，仅成员可读。
  - RED/GREEN：在 `AssetServiceTest` 为内存仓储补 `findByBookId` 并先写成员列表/非成员 404 用例；在 `ApiIntegrationTest` 先写上传后 GET 列表（200、元数据存在且无 `storageKey`）、非成员 404、未认证 401 的用例。运行 `cd server && ./mvnw -B -pl eb-application -Dtest=AssetServiceTest test` 与 `./mvnw -B -pl eb-bootstrap -am -Dtest=ApiIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`，确认新增用例先失败；再实现仓储/服务/控制器查询，重跑两条命令通过。
  - Verify: 实际执行 `./mvnw -B -pl eb-application -am "-Dtest=AssetServiceTest" "-Dsurefire.failIfNoSpecifiedTests=false" test` → `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0`、BUILD SUCCESS；`./mvnw -B -pl eb-bootstrap -am "-Dtest=ApiIntegrationTest" "-Dsurefire.failIfNoSpecifiedTests=false" test` → `Tests run: 11, Failures: 0, Errors: 0, Skipped: 0`、BUILD SUCCESS。全量 verify 交由 1.4。

- [x] 1.2 前端带认证取图、刷新恢复、上传成功提示以缩略图加载成功为前提
  - Files: `app/src/api/client.ts`、`app/src/api/client.test.ts`、`app/src/views/BookView.vue`、`app/src/styles.css`、`app/e2e/visual/visual.spec.ts`（mock 补 `/books/b-visual/assets` → `[]`）
  - Interfaces: `api.listAssets(bookId): Promise<Asset[]>`；`api.assetBlob(path): Promise<Blob>`（带 `Authorization: Bearer`，401 走 `handleUnauthorized()` 并抛 `ApiError`）；`BookView` 用 `photos: PhotoItem[]` 管理每张照片的对象 URL 与加载状态，`loadPhoto(photo)` 先 `api.assetBlob` 再 `new Image()` 解码成功才标 ready；卸载/重载时 revoke；上传 `await api.uploadAsset` 后 `await loadPhoto(photo)` 成功才 `ElMessage.success('照片已上传')`，图片失败时显示可读错误且不显示成功提示。
  - RED/GREEN：`client.test.ts` 先写 `assetBlob` 用例并实际看到 `TypeError: api.assetBytes/api.assetBlob is not a function`（RED：2 failed | 8 passed），实现后 `pnpm exec vitest run src/api/client.test.ts` → 10 passed；总单测 `pnpm exec vitest run` → 5 files / 28 tests passed。评审后补同源校验与删除 `assetUrl` 导出用例（RED：2 failed | 10 passed → GREEN：12 passed）；最终总单测 `pnpm exec vitest run` → 5 files / 30 tests passed；`pnpm run build` → `vue-tsc --noEmit && vite build` 成功（仅原有 chunk 体积提示）。视觉 mock 补 `/books/b-visual/assets` 返回 `[]`，避免把 `{data:null}` 当数组。
  - Verify: 最终 30 tests / build 成功即证据；真实上传/刷新/解码与卸载清理由 1.3 Playwright 验证。

- [x] 1.3 Playwright 真实后端回归：缩略图解码成功且刷新后仍可见
  - Files: 新增 `app/e2e/desktop/story-photo.spec.ts`；更新 `app/e2e/desktop/full-chain.spec.ts`（上传照片后增加 `naturalWidth > 0` 与无 `photo-error` 断言）；`app/e2e/visual/visual.spec.ts` 的 mock 已在 1.2 补 `/books/b-visual/assets` → `[]`。
  - Interfaces: 测试走真实 UI `/#/books/{bookId}`，`setInputFiles('e2e/fixtures/photo.png')`；断言上传后 `asset-thumb` 数量 1、`img.complete && naturalWidth > 0 && naturalHeight > 0`、提示「照片已上传」，并核对每次 `GET /api/v1/assets/{id}` 均 200 且带 `Authorization: Bearer`；`page.reload()` 后数量仍 1、实际解码成功、无 `photo-error`、无照片控制台错误；另检查同账号另一本书不显示这张照片。第二个用例拦截图片 GET 返回 503：上传成功后断言 `photo-error`/`asset-failed` 出现、不出现成功 toast、无破图 `<img>`，取消拦截刷新后恢复可解码缩略图。
  - RED/GREEN：用旧主仓库服务（5173 + 18080）运行 `pnpm exec playwright test e2e/desktop/story-photo.spec.ts --project=desktop` → `2 failed | 1 passed`（成功路径在 `naturalWidth` 断言失败、失败路径找不到 `photo-error`）；停旧服务、构建当前工作树 jar 后用 `pnpm exec playwright test e2e/desktop/story-photo.spec.ts --project=desktop` → `3 passed`（含 setup）；修复测试自身后全量 `pnpm exec playwright test` → `26 passed (1.5m)`。独立评审后补 2 个回归用例并修复 Important：列表失败整页不可用（RED：heading not found → GREEN 3 passed）与卸载后在途异步泄漏对象 URL（RED：1 failed/2 passed → GREEN 3 passed）；新增 `client.test.ts` 跨源拒绝用例（RED：2 failed | 10 passed → GREEN 12 passed）。期间发现并修复刷新后缩略图不更新的 Vue 响应式回归；最终全量 `pnpm exec playwright test` → `28 passed (1.7m)`（1 setup + 12 visual + 14 desktop + 1 mobile），含 `full-chain` 真实照片解码断言。测试只排除与本链路无关的既有 `/favicon.ico` 404 控制台噪声，并显式断言无其他失败响应。
  - Verify: 最终全量 E2E 28 passed；新增测试通过数、照片接口 200 + Bearer 断言均来自真实后端与浏览器。

- [ ] 1.4 文档、全量验证与评审收尾
  - Files: `docs/04-数据模型与接口契约.md`（在 P1 讲述/照片接口说明处补充 `GET /books/{id}/assets` 的成员范围与返回字段）；`README.md`/`ROADMAP.md` 如行为说明受影响则同步；`openspec/changes/hotfix-story-photo-display/tasks.md`
  - RED/GREEN 不适用（文档与验证任务）；执行：`cd server && ./mvnw -B verify`；`cd app && pnpm test && pnpm build && pnpm e2e`（Node 24 用 `$env:npm_config_manage_package_manager_versions='false'`）；`python scripts/check_links.py`；`openspec validate "hotfix-story-photo-display" --strict`；`openspec status --change "hotfix-story-photo-display" --json`。请独立评审（requesting-code-review）并修复 Critical/Important；按仓库流程提交、更新任务勾选、归档并合并到 main，重启本地前端/后端服务供用户复测。合并前不 push。
  - Verify: 所有命令的真实输出通过（server verify 测试失败 0、app test/build/e2e 通过、links 0 broken、validate strict 通过、tasks 全 `[x]`、工作区干净、服务可用且上传照片可见），更新交接记录。
