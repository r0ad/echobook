# Tasks

## 1. 规格与领域事实校验

- [x] 1.1 在 `server/eb-domain/src/test/java/io/r0ad/echobook/domain/draft/FactCheckerTest.java` 先写失败测试：数字/年份/人名/地名/机构名抽取、原文有据为 `supported`、无据为 `unsupported`、不确定不误报、输出确定性；实现 `FactChecker` 及 `ExtractedFact`/`FactType`/`FactStatus` 使测试通过，运行 `server/mvnw.cmd -pl eb-domain -am test -Dtest=FactCheckerTest` 通过并提交 `feat(add-draft-fact-check): 1.1 领域事实抽取与原文依据判定`。

## 2. 持久化与事实查询

- [x] 2.1 先写仓储/服务失败测试（生成成稿返回事实与 `pendingFacts`、旧版本事实只读、查询受权限约束），新增 `V8__draft_fact_check.sql`、扩展 `JdbcDraftRepository` 与领域模型保存/读取事实；运行相关 Maven 测试通过并提交 `feat(add-draft-fact-check): 2.1 事实持久化与成稿查询`。
- [x] 2.2 先写 API/前端失败测试：`GET /drafts/{id}/facts` 返回结构、权限与未知用户状态；实现控制器端点与 `Views` DTO；运行对应 Maven 测试通过并提交 `feat(add-draft-fact-check): 2.2 事实查询接口`。

## 3. 逐条处置与版本化

- [x] 3.1 先写失败测试：`confirm`/`correct`/`remove` 各生成版本 +1 的新版本、旧版本及旧事实不变、baseVersion 过期冲突、`correct` 仍校验逐字出处、删除最后一段被拒、重复处置被拒；在 `DraftService`/仓储实现；运行 Maven 测试通过并提交 `feat(add-draft-fact-check): 3.1 逐条事实处置与版本化`。
- [x] 3.2 先写 API 失败测试：`POST /drafts/{id}:resolve-fact` 三动作返回 DraftView、非法/无权限状态码；实现控制器与 DTO；测试通过并提交 `feat(add-draft-fact-check): 3.2 事实处置接口`。

## 4. 最终稿与预览门禁

- [x] 4.1 先写失败测试：有未处理事实的成稿确认入书返回 `EB-40904` 且不追加确认；全部确认后可确认；已确认最终稿带未处理事实时 PDF 预览返回 `EB-40904` 不生成文件；使用讲述原话不受影响；实现 `FinalSelectionService`、`ResolvedFinal` 与预览门禁；运行 Maven 相关测试通过并提交 `feat(add-draft-fact-check): 4.1 事实门禁接入确认与预览`。

## 5. 前端核对体验与验证

- [x] 5.1 先写前端失败测试（`app/pnpm test`）：事实列表渲染、未处理时禁用确认入书并显示原因、`confirm`/`correct`/`remove` 携带 baseVersion 并刷新版本；实现类型、API 与 `DraftView.vue`；运行 `app/pnpm test`、`app/pnpm build` 通过并提交 `feat(add-draft-fact-check): 5.1 成稿页事实核对`。
- [x] 5.2 运行 `mvnw -B verify`（server）、`pnpm test`、`pnpm build`（app）、`python scripts/check_links.py`、`openspec validate add-draft-fact-check --strict`；同步 README/ROADMAP 并提交 `docs(add-draft-fact-check): 5.2 文档与验证`。
