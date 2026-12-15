# Tasks

> 每个任务先补失败测试（RED）再实现到通过（GREEN），完成后勾选并提交；Maven 命令示例使用 `./mvnw`，Windows 可替换为 `mvnw.cmd`。测试类名与命令中的 `-Dtest` 仅为定位，若最终命名调整须同步本文件并在计划中记录。

## 1. 领域模型与持久化基础

- [x] 1.1 在 `eb-domain` 新增 `FinalSource`、`StoryConfirmation`、`FinalStatus` 与 `StoryConfirmationRepository`（只追加：`findLatestByStory`、`findLatestByBookId`、`appendIfAbsent`），并用 `StoryConfirmationTest` 覆盖 revision≥1、DRAFT 必带 draftId、ORIGINAL 的 draftId 必须为空；验证：`cd server && ./mvnw -B -pl eb-domain -am test -Dtest=StoryConfirmationTest -Dsurefire.failIfNoSpecifiedTests=false`。
- [x] 1.2 在 `DraftParagraph` 增加 `normalizeForConfirmation(text, needsConfirmation)` 并让 `of(...)` 复用：待确认正文折叠重复尾部 `[待确认]` 后恰好追加一个，无需核对时原样；新增 `DraftParagraphTest` 覆盖已带一个、带两个、带空白变体、无标记、无需核对原样与规范化后超长；验证：同 1.1 范围运行 `DraftParagraphTest` 全通过。
- [x] 1.3 新增 Flyway V7 `eb_story_confirmation`（含 `UNIQUE(story_id, revision)`、来源与 draft_id 检查约束、book_id 索引）及 `JdbcStoryConfirmationRepository`；`JdbcStoryConfirmationRepositoryTest` 验证迁移可执行、最新/按书最新查询、同 revision 二次插入返回 `false`、非法约束仍抛异常；验证：`cd server && ./mvnw -B -pl eb-infrastructure -am test -Dtest=JdbcStoryConfirmationRepositoryTest -Dsurefire.failIfNoSpecifiedTests=false`。
- [x] 1.4 为 `DraftRepository` 增加原子 `boolean trySave(Draft, List<DraftParagraph>)`，实现 `JdbcDraftRepository` 事务与 `InMemoryDraftRepository` 冲突不覆盖；`JdbcDraftRepositoryTest` 验证同 story/version 返回 `false`、重复版本不覆盖旧行、段落插入失败时草稿与段落全部回滚；验证：`cd server && ./mvnw -B -pl eb-infrastructure -am test -Dtest=JdbcDraftRepositoryTest -Dsurefire.failIfNoSpecifiedTests=false`。

## 2. 成稿人工修订

- [x] 2.1 在 `ErrorCode` 增加 `DRAFT_VERSION_CONFLICT(EB-40902, 409)` 与 `FINAL_DRAFT_UNAVAILABLE(EB-40903, 409)`；在 `DraftService` 增加 `revise(userId, bookId, draftId, baseVersion, title, paragraphs)` 的成员/归属校验与整笔校验（标题 1..80、非空段落、正文非空、出处非空且 ≤1000 并在 `story.content()` 逐字出现、过期 baseVersion 409、非法字段 400），`DraftServiceTest` 覆盖每类拒绝与不落库；验证：`cd server && ./mvnw -B -pl eb-application -am test -Dtest=DraftServiceTest -Dsurefire.failIfNoSpecifiedTests=false`。
- [x] 2.2 完成 `DraftService.revise` 成功路径：按 `(text, sourceQuote)` 一对一继承待确认标记、新增/改写追加唯一标记且计入 2000 字、新版本 `version=base+1`、`generatedBy="manual"`、新 id、序号从 1 连续、旧版与原文不变、`trySave=false` 映射 409；扩展 `DraftServiceTest` 覆盖重排/删除/新增/改写/超长/保存冲突；验证：同上运行 `DraftServiceTest` 全通过。
- [x] 2.3 在 `DraftController` 暴露 `POST /api/v1/books/{bookId}/drafts/{draftId}:revise`，请求体 `{baseVersion,title,paragraphs:[{text,sourceQuote}]}`，响应 `ApiResponse<DraftView>`；扩展 `DraftControllerTest` 覆盖成功返回新版本、400 `EB-40001`、409 `EB-40902`、404 `EB-40401`；验证：`cd server && ./mvnw -B -pl eb-presentation -am test -Dtest=DraftControllerTest -Dsurefire.failIfNoSpecifiedTests=false`。

## 3. 最终稿确认、状态查询与接口

- [x] 3.1 新增 `InMemoryStoryConfirmationRepository` 与 `FinalSelectionService.confirm`：成员/故事/草稿归属校验、非法 source/draftId 400、同选择幂等、换选择追加递增 revision、唯一键冲突重读重试；新增 `FinalSelectionServiceTest` 覆盖确认草稿、重复确认、成稿→原话→旧版三条记录、借错草稿/非成员 404、并发 `appendIfAbsent` 前两次返回 false 后成功；验证：`cd server && ./mvnw -B -pl eb-application -am test -Dtest=FinalSelectionServiceTest -Dsurefire.failIfNoSpecifiedTests=false`。
- [x] 3.2 实现 `FinalSelectionService.list` 与 `resolveForPreview`：按讲述顺序返回状态、未确认不写记录且 `confirmed=false/revision=0`、确认草稿含版本、坏草稿引用（缺失/归属不符/无段落）在 list 为 `confirmed=false`、在预览解析抛 409 `EB-40903`、原话/未确认解析为原文、解析只读；扩展 `FinalSelectionServiceTest` 覆盖所有分支；验证：同上测试全通过。
- [x] 3.3 在 `Views` 增加 `FinalStatusView`，新增 `FinalController` 暴露 `PUT /api/v1/books/{bookId}/stories/{storyId}/final`（body `{source, draftId?}`）与 `GET /api/v1/books/{bookId}/finals`；新增 `FinalControllerTest` 覆盖 200 确认/查询、同一选择幂等、400 非法请求、404 非成员/错资源、未登录 401 由既有鉴权链路返回；验证：`cd server && ./mvnw -B -pl eb-presentation -am test -Dtest=FinalControllerTest -Dsurefire.failIfNoSpecifiedTests=false`。

## 4. 预览装配、段落排版与端到端

- [x] 4.1 将 `PreviewStory` 改为标题 + 段落列表，`PreviewService` 注入 `FinalSelectionService` 并以 `resolveForPreview` 装配每篇标题与段落；在 `ApplicationConfig` 注册 `StoryConfirmationRepository`、`FinalSelectionService` 及新 `PreviewService`，同步所有手工 new 的测试与调用点；扩展 `PreviewServiceTest` 验证确认草稿使用该版标题/全部段落、未确认/原话/确认原话使用原文、坏引用 `EB-40903`、仍先校验目录、渲染不改确认状态；验证：`cd server && ./mvnw -B -pl eb-application -am test -Dtest=PreviewServiceTest -Dsurefire.failIfNoSpecifiedTests=false`。
- [x] 4.2 修改 `PdfBoxPreviewRenderer` 按段落写入：保留段内 `\r\n/\r/\n` 换行、空行与顺序，段间追加固定可辨识间距并在跨页时不在页首页尾画空距；扩展 `PdfBoxPreviewRendererTest` 以 `PDFTextStripper` 捕获 `TextPosition` 断言三段顺序与文本、段内换行保留、相邻段纵向间距大于段内行距、短段不并到同一行；验证：`cd server && ./mvnw -B -pl eb-infrastructure -am test -Dtest=PdfBoxPreviewRendererTest -Dsurefire.failIfNoSpecifiedTests=false`。
- [x] 4.3 扩展服务端 HTTP E2E：`DraftE2ETest` 覆盖生成→修订 v2→旧版仍可查；`PreviewE2ETest` 通过真实接口完成修订/确认 v2 后请求预览并用 PDFBox 提取文本断言标题与 v2 全部段落出现、v1/未确认特有内容不出现、切回原话后恢复原文、坏草稿引用返回 409 `EB-40903` 且响应非 PDF、仅预览不新增确认记录或改 revision；验证：`cd server && ./mvnw -B -pl eb-bootstrap -am test -Dtest="DraftE2ETest,PreviewE2ETest" -Dsurefire.failIfNoSpecifiedTests=false`。

## 5. 前端成稿页与预览页

- [x] 5.1 在 `app/src/api/types.ts` 增加 `FinalSource/FinalStatus/ParagraphRevision/ReviseDraftPayload`，`client.ts` 增加 `reviseDraft/confirmFinal/listFinals`；新增纯函数模块 `app/src/lib/finalSelection.ts`（来源汇总计数、所选草稿是否被确认、待核对是否需勾选、修订 payload 构造）与 `finalSelection.test.ts`；验证：`cd app && pnpm test` 通过且 `pnpm build` 无类型错误。
- [x] 5.2 改造 `DraftView.vue` 为「候选草稿 / 已确认入书 / 已确认使用原话」三标签，支持对特定草稿显示已确认状态、待核对勾选「已对照原话核对这一版」前不发送确认、确认具体草稿版本或原话并刷新状态、选回旧版确认；新增 `app/e2e/desktop/draft-final.spec.ts` 覆盖三标签切换、待核对拦截与确认成功、切原话确认；验证：`cd server && ./mvnw -B -DskipTests package` 后 `cd app && pnpm exec playwright test e2e/desktop/draft-final.spec.ts --project=desktop` 通过。（实现备注：联调补齐 WebConfig CORS `PUT` 放行，`CorsConfigTest` 4/4 通过；Playwright 2/2 通过。）
- [x] 5.3 在 `DraftView.vue` 支持编辑标题与有序段落（增删/改正文与出处）、暂存本地列表、以当前版本为 `baseVersion` 保存新版本、刷新版本并保留旧版可查；保存新版本后显示「尚未入书」提示且不改变已确认入书版本；409 显示冲突与 `reload-draft` 重新载入入口且不把未保存修改标为已保存；扩展 `draft-final.spec.ts` 覆盖编辑保存、新版本未入书、确认新版生效、模拟版本冲突重新载入；验证：重建后端 jar 后运行同一 Playwright 用例通过且 `cd app && pnpm build` 通过。（实现备注：非最新版只读并提示；`draft-final.spec.ts` desktop 3/3 通过，含 setup、5.2 与 5.3；`pnpm test` 26/26、`pnpm build` 通过。）
- [x] 5.4 改造 `PreviewView.vue`：加载 `listFinals(bookId)` 并展示「已确认成稿 N 篇 / 使用讲述原话 M 篇 / 尚未确认，暂按原话 K 篇」及坏草稿引用告警；生成预览成功后刷新汇总，`EB-40903` 时清除旧 PDF/页数并显示错误；空态与页眉改为校对预览口径；新增 `preview-final.spec.ts` 覆盖混合状态计数、确认草稿后重新生成计数变化且 PDF 页面可见、坏引用 409 错误不保留旧 PDF；验证：重建后端 jar 后 `cd app && pnpm exec playwright test e2e/desktop/preview-final.spec.ts --project=desktop` 通过。（实现备注：生成前先释放旧 blob/清空页数，失败不恢复旧 PDF；`preview-final.spec.ts` desktop 3/3 通过，覆盖真实 PDF 下载与坏引用告警；`pnpm build` 通过。）

## 6. 全链回归与文档

- [x] 6.1 扩展 `app/e2e/desktop/full-chain.spec.ts` 贯穿「生成成稿→编辑保存新版→勾核对→确认成稿→预览显示已确认成稿并生成/下载 PDF→改选原话→预览恢复来源计数并重新生成」，并确认窄屏现有用例仍通过；验证：重建后端 jar 后 `cd app && pnpm e2e` 通过（含移动端现有用例）。（实现备注：`full-chain.spec.ts` 覆盖 v1→编辑保存 v2、旧版只读、勾核对后确认、预览计数与两次 PDF 下载、改选原话后重新生成；`mobile-shell.spec.ts` 增窄屏成稿编辑取消与预览生成回归并断言无脚本异常/横向溢出；`visual.spec.ts` 补 `/finals` mock。验证：`pnpm exec playwright test --reporter=line` 24/24 通过，含 setup、桌面 10、移动 1、视觉 12；本机 pnpm 10.2.1 缺少 packageManager 指定版本 12.28.0，直接 `pnpm e2e` 在 webServer 子进程失败，故以等价的本地 `playwright test` 执行并记录。）
- [x] 6.2 同步文档：`README.md` 当前状态与测试数、`ROADMAP.md` 成稿修订/最终稿确认/预览入书条目、`docs/04-数据模型与接口契约.md` 增补 V7 与三个新端点口径、`docs/05-AI能力设计.md` 更新成稿实现进度（人工修订/待确认/最终稿选择已落地，事实自动校验等仍未做）；验证：`python scripts/check_links.py` 0 坏链，且文档中的端点/表名与实现一致。（实现备注：README 测试数更新为当前实际 289；docs/04 增 §4.12 并补实现口径注记，修正早期错误码草案与当前枚举的差异，并记录鉴权先于语法校验、预览校验全书讲述的口径；docs/05 标明逐字出处与人工修订不等同事实自动校验。`python scripts/check_links.py` → files 185 bad 0，`git diff --check` 通过。）
- [x] 6.3 全量质量门禁：`cd server && ./mvnw -B verify`、`cd app && pnpm test && pnpm build && pnpm e2e`、`python scripts/check_links.py`、`openspec validate connect-drafts-to-preview --strict` 与 `openspec status --change connect-drafts-to-preview --json`；确认无新增依赖、无主规格手改、任务清单全部勾选，并整理验证输出供评审。（评审后修复记录：独立评审指出两处 Important 校验顺序/口径问题和一处 Important 文案不精确。① 非成员/坏资源以畸形请求访问修订或最终稿接口时必须先 404 而非 400：`DraftService.revise` 改接收 `Integer baseVersion`，控制器不再先做参数校验；`FinalSelectionService.confirm` 改接收原始 `String source`，先成员/故事归属再解析；`DraftControllerTest`/`FinalControllerTest`/`DraftServiceTest`/`FinalSelectionServiceTest`/`DraftE2ETest` 补测，先看到非成员畸形请求得到 400 的 RED，再 GREEN 返回 404 `EB-40401`。② 预览原仅解析目录内讲述，与预览页按全书统计的告警口径不一致：`PreviewService.render` 改为装配前解析全书每篇讲述（含暂未入目录者），任一坏引用 409 `EB-40903`；`PreviewServiceTest`/`PreviewE2ETest` 补测并看到 RED→GREEN。③ 待核对复选框文案精确改为「已对照原话核对这一版」，并在 `draft-final.spec.ts` 加无障碍名称断言；另收紧编辑标题 `maxlength=80`、修订保存后版本列表即时并入新版（刷新失败不丢已保存状态）、预览页组件卸载时忽略在途结果并释放 blob。④ `preview-final.spec.ts` 坏引用场景改为同时 mock `GET /finals` 与 `POST :render-preview` 的一致契约，真实后端「目录外讲述坏草稿阻止预览」由 `PreviewE2ETest` 覆盖。评审无未决 Critical/Important；`JdbcDraftRepository.trySave` 在 PostgreSQL 的冲突回滚依赖唯一键事务语义仅经 H2 验证，列为后续部署注意事项。全量验证：`mvnw.cmd -B verify` → 55 个测试类 289 tests / 0 failures / 0 errors / 0 skipped，BUILD SUCCESS；`pnpm test` → 26/26，`pnpm build` 通过；`pnpm exec playwright test --reporter=line` → 24 passed（1.5m）；`python scripts/check_links.py` → files 185 bad 0；`git diff --check` 通过；`openspec validate --strict` 通过、`status` 20/20 任务完成并勾选；未新增依赖，`openspec/specs/**` 未改。）

## Workflow follow-up

- 实现分支完成、全量测试与评审通过后，由用户选择本地合并、开 PR 或保留分支，不擅自合并或推送。
- 用户确认后按 OpenSpec 流程归档 change，归档后由 `openspec archive` 更新主规格；本次不改 `openspec/specs/**`。
