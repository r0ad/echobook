# hotfix-story-photo-display 执行计划

## Goal

修复讲述页上传照片后破图、刷新后照片消失的问题：上传后展示真正解码成功的缩略图，刷新后从服务端恢复照片，加载失败不假报成功，同时保持照片接口的成员鉴权边界。

## Architecture

- 服务端新增成员专属的 `GET /api/v1/books/{bookId}/assets` 元数据列表；下载接口继续要求 Bearer 认证。
- 前端通过 `api.listAssets` 读取照片列表，通过 `api.assetBlob` 带认证头取回二进制并用临时对象 URL 渲染缩略图，卸载/重载时释放；上传成功后等待缩略图加载完成再提示成功。
- Playwright 真实后端用例覆盖上传解码与刷新恢复；服务端单测/集成测试覆盖成员列表与非成员 404、未登录 401。

## Tech Stack

Java 17 + Spring Boot 4.2.x + JdbcClient + H2/MySQL 兼容 SQL + Flyway（无需新迁移）；Vue 3 + TypeScript + Vite + Element Plus；Vitest + Playwright；不新增依赖。

## Spec

- `openspec/changes/hotfix-story-photo-display/proposal.md`
- `openspec/changes/hotfix-story-photo-display/specs/app-shell/spec.md`
- `openspec/changes/hotfix-story-photo-display/specs/book-core/spec.md`
- `openspec/changes/hotfix-story-photo-display/design.md`

## Global Constraints

- 每个任务遵守 TDD（RED → GREEN → 重构），提交带任务编号；只在 `change/hotfix-story-photo-display` 分支与 `.worktrees/hotfix-story-photo-display` 工作树开发。
- 不把照片下载改为匿名公开，不把 JWT 放进 URL 查询串；不放宽既有上传格式/大小限制；不改数据库表结构；不新增依赖。
- 不修改用户当前服务的数据；部署修复后重启服务前说明 dev-lite 内存数据会被重置。
- 遵循 Conventional Commits；不 push、不合并前先完成验证与评审。

## Review Focus

- 权限边界：`GET /books/{bookId}/assets` 必须登录且仅成员可读，非成员统一 404，不泄露内部字段（如 `storageKey`）。
- 资源与错误处理：对象 URL 在重载/卸载时释放；上传成功但缩略图加载失败时不显示成功提示，页面显示可读错误。
- 回归覆盖：E2E 断言 `naturalWidth > 0` 且刷新后仍存在；更新视觉 mock，保证全量 E2E 通过。

## Tasks

### 任务 1.1 后端新增成员专属的书内照片列表接口

- **Files**：`server/eb-domain/src/main/java/io/r0ad/echobook/domain/asset/AssetRepository.java`、`server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/persistence/JdbcAssetRepository.java`、`server/eb-application/src/main/java/io/r0ad/echobook/application/asset/AssetService.java`、`server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/api/AssetController.java`、`server/eb-application/src/test/java/io/r0ad/echobook/application/asset/AssetServiceTest.java`、`server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/ApiIntegrationTest.java`。
- **Interfaces**：`AssetRepository.findByBookId(String): List<Asset>`；`AssetService.listForMember(String bookId, String userId): List<Asset>`；`GET /api/v1/books/{bookId}/assets` 返回 `ApiResponse<List<Views.AssetView>>`，按 `created_at DESC, id DESC`。
- **TDD**：先补失败测试并在 `server` 运行 `./mvnw -B -pl eb-application -Dtest=AssetServiceTest test` 与 `./mvnw -B -pl eb-bootstrap -am -Dtest=ApiIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test` 看到失败；实现查询、成员校验与接口后重跑通过；commit `fix(asset): 1.1 增加成员专属照片列表接口`。
- **Verify**：两条测试命令 BUILD SUCCESS，失败 0。

### 任务 1.2 前端带认证取图、刷新恢复与上传成功提示修正

- **Files**：`app/src/api/client.ts`、`app/src/api/client.test.ts`、`app/src/views/BookView.vue`、`app/src/styles/styles.css`、`app/e2e/visual/visual.spec.ts`。
- **Interfaces**：`api.listAssets(bookId): Promise<Asset[]>`；`api.assetBlob(path): Promise<Blob>`；`BookView` 的 `assetUrls`、`loadAssetUrl`、`load()`、`onFile()` 与 `onBeforeUnmount` 清理。
- **TDD**：先在 `client.test.ts` 写 `assetBlob` 的认证头/成功/401/错误测试并运行失败（RED）；实现 API 方法后通过；改组件列表加载、缩略图渲染、对象 URL 释放与上传提示时序；更新视觉 mock 补 `/books/b-visual/assets` 返回 `[]`；运行 `pnpm test` 与 `pnpm build`；commit `fix(app-shell): 1.2 以认证请求加载讲述照片并恢复刷新展示`。
- **Verify**：`pnpm test` 全绿、`pnpm build` 成功。

### 任务 1.3 Playwright 真实后端回归与全量 E2E

- **Files**：新增 `app/e2e/desktop/story-photo.spec.ts`；更新 `app/e2e/desktop/full-chain.spec.ts`；按需更新 `app/e2e/visual/visual.spec.ts`。
- **Interfaces**：真实 UI 上传 `e2e/fixtures/photo.png`，断言 `[data-testid="asset-thumb"]` 存在、`naturalWidth > 0`、提示「照片已上传」、刷新后仍解码成功且无图片加载 console error。
- **TDD**：先在旧实现（或回退前端变更的临时运行）确认新增断言失败（RED），应用修复后测试通过（GREEN），再跑全量 `pnpm e2e`；commit `test(e2e): 1.3 覆盖讲述照片上传解码与刷新恢复`。
- **Verify**：新增用例通过，`pnpm e2e` 全绿并记录通过数。

### 任务 1.4 文档、全量验证与评审收尾

- **Files**：`docs/04-数据模型与接口契约.md`（如相关接口说明位置存在则补充，否则在变更记录写明不改原因）；`openspec/changes/hotfix-story-photo-display/tasks.md`；必要时 `README.md`/`ROADMAP.md`。
- **TDD**：不适用（文档与验证任务）。
- **Verify**：`cd server && ./mvnw -B verify`；`cd app && pnpm test && pnpm build && pnpm e2e`；`python scripts/check_links.py`；`openspec validate "hotfix-story-photo-display" --strict`；独立评审通过并修复 Critical/Important；提交、勾选任务、归档、合并 `change/hotfix-story-photo-display` 到 main，重启本地服务复测；`git status --short` 干净。commit 分别记录文档/验证与合并，不 push。
