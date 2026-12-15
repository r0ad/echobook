# connect-drafts-to-preview 执行计划

> **Goal**：让成稿可以人工修订成不可变新版本，并以只追加的最终稿选择明确「哪一版（或讲述原话）最终入书」；PDF 预览按生效选择装配并按段排版，界面如实展示来源与状态。
>
> **Architecture**：在 `draft` 领域增加 `FinalSource / StoryConfirmation / FinalStatus / StoryConfirmationRepository`，由 `FinalSelectionService` 承载确认、幂等、并发重试、状态查询与预览解析；`DraftService.revise` 复用 `Draft`/`DraftParagraph` 生成不可变新版本；`PreviewService` 不再直读 `story.content`，而是消费 `FinalSelectionService.resolveForPreview`，`PdfBoxPreviewRenderer` 按段落列表排版。JDBC 仓储继续用 `JdbcClient`，新增 V7 迁移；HTTP 层新增修订/确认/状态接口；Vue 3 成稿页增加编辑与三标签确认流，预览页展示来源统计。
>
> **Tech Stack**：Java 17、Spring Boot 4.2.x、JdbcClient、Flyway、H2/PostgreSQL、PDFBox；Vue 3 + Element Plus + Vite + TypeScript；Vitest、Playwright。不新增任何依赖。
>
> **Spec**：[proposal](../../../openspec/changes/archive/2026-12-15-connect-drafts-to-preview/proposal.md)、[draft delta](../../../openspec/changes/archive/2026-12-15-connect-drafts-to-preview/specs/draft/spec.md)、[book-render delta](../../../openspec/changes/archive/2026-12-15-connect-drafts-to-preview/specs/book-render/spec.md)、[design](../../../openspec/changes/archive/2026-12-15-connect-drafts-to-preview/design.md)、[tasks](../../../openspec/changes/archive/2026-12-15-connect-drafts-to-preview/tasks.md)。规格与本文冲突以 specs 为准；实现取舍以 design 的 D1–D7 为准。任务编号与 `tasks.md` 的 20 条一一对应（2026-12-15 对齐）。
>
> **Global Constraints**：只在 worktree `D:\ws-yl\echobook\.worktrees\connect-drafts-to-preview` 的当前分支 `change/connect-drafts-to-preview` 开发；禁止直接改 `openspec/specs/**`；每个任务严格 RED → GREEN → 提交，提交信息含任务编号；不引入依赖、不做商业功能、不把音频/ASR 带入 P1、不编造事实；AI/草稿文本出处必须逐字可回溯；旧版本与确认记录不可改删；不使用 `force` 类旁路。
>
> **Review Focus**：`DraftService.revise` 的继承/整笔拒绝/标记规范化；`FinalSelectionService` 的幂等与唯一键并发重试；`PreviewService` 不回退原话且只读；PDF 段落边界、段间距与段内换行；成稿页新版本不自动入书、待确认勾选、409 重载；预览来源计数与重新生成一致。

## 约定与命令

- 单模块测试：`cd server; ./mvnw.cmd -B -pl <module> -am -Dtest=<TestClass> -Dsurefire.failIfNoSpecifiedTests=false test`。模块：`eb-domain`、`eb-application`、`eb-infrastructure`、`eb-presentation`、`eb-bootstrap`。
- 前端：`cd app; pnpm test -- <file>`、`pnpm build`、Playwright `pnpm exec playwright test <spec> --project=desktop`（桌面项目名以 `playwright.config.ts` 为准）；全量 `pnpm e2e`。桌面 E2E 使用已构建后端 jar，改后端后先 `cd server; ./mvnw.cmd -B -DskipTests package`。
- Java 新文件沿用本仓现有风格（以同包现有文件为准，仓库当前无 SPDX 头先例，不新增依赖）；TS/Vue 沿用项目现有风格。
- 每个任务提交：`<type>(<scope>): <编号> <一句话>`；scope 用 `draft`/`book-render` 或变更名。不 push、不合并、不归档。
- 执行计划与 tasks 不一致或发现设计缺口时，在 ledger 写 `Ruling: <决定> — <理由> — <错了的代价>`。

## 1. 最终稿选择的领域与持久化基础

### 1.1 领域类型与仓储端口
Files：新增 `server/eb-domain/.../domain/draft/FinalSource.java`、`StoryConfirmation.java`、`FinalStatus.java`、`StoryConfirmationRepository.java`，测试 `StoryConfirmationTest.java`。
Interfaces（2026-12-15 按 design 修订）：`enum FinalSource { ORIGINAL, DRAFT }`；`record StoryConfirmation(String id, String bookId, String storyId, int revision, FinalSource source, String draftId, String confirmedBy, Instant confirmedAt)` 紧凑构造校验 revision≥1、source 非空、DRAFT 必带非空 draftId、ORIGINAL 的 draftId 必须 null；`record FinalStatus(String storyId, boolean confirmed, FinalSource source, String draftId, Integer draftVersion, int revision, String confirmedBy, Instant confirmedAt)` 支持四种合法状态：未确认空状态、已确认 ORIGINAL、已确认 DRAFT、以及坏引用 `confirmed=false,source=DRAFT,draftId=原值,draftVersion=null,revision≥1,confirmedBy/At 保留`；`interface StoryConfirmationRepository { Optional<StoryConfirmation> findLatestByStory(String storyId); List<StoryConfirmation> findLatestByBookId(String bookId); boolean appendIfAbsent(StoryConfirmation confirmation); }`（按书查询返回每篇最新一条的列表）。
Steps：RED 写 `StoryConfirmationTest` 覆盖合法 DRAFT/ORIGINAL、revision 0/负数、DRAFT 缺 draftId、ORIGINAL 带 draftId、FinalStatus unconfirmed/confirmed ORIGINAL/DRAFT、异常字段组合。跑 `cd server; ./mvnw.cmd -B -pl eb-domain -am -Dtest=StoryConfirmationTest -Dsurefire.failIfNoSpecifiedTests=false test` 看失败。GREEN 实现并通过；提交 `feat(draft): 1.1 增加最终稿选择领域类型`。

### 1.2 待确认标记规范化
Files：`server/eb-domain/.../domain/draft/DraftParagraph.java`，新增 `DraftParagraphTest.java`。
Interfaces：`public static String normalizeForConfirmation(String text, boolean needsConfirmation)`；`of(...)` 复用；`needsConfirmation=false` 返回原文；true 时剥除重复尾部 `[待确认]`（含尾随空白）后追加恰好一个 `[待确认]`，结果 > 2000 字抛 `IllegalArgumentException`。
Steps：RED 写单测：已带一个、两个、带空白变体、无标记、无需核对原样、边界 1995/1996/2000 与规范化后 2001 超长；跑 `DraftParagraphTest` 看失败。GREEN 实现、现有 `DraftParagraph.of` 全绿；提交 `feat(draft): 1.2 规范化待确认标记`。

### 1.3 确认记录表与 JDBC 仓储
Files：新增 `server/eb-infrastructure/src/main/resources/db/migration/V7__story_confirmation.sql`、`server/eb-infrastructure/.../infrastructure/persistence/JdbcStoryConfirmationRepository.java`、`JdbcStoryConfirmationRepositoryTest.java`。
表：`eb_story_confirmation(id VARCHAR(36) PRIMARY KEY, story_id VARCHAR(36) NOT NULL, book_id VARCHAR(36) NOT NULL, revision INT NOT NULL CHECK (revision >= 1), source VARCHAR(16) NOT NULL CHECK (source IN ('ORIGINAL','DRAFT')), draft_id VARCHAR(36) NULL, confirmed_by VARCHAR(36) NOT NULL, confirmed_at TIMESTAMP WITH TIME ZONE NOT NULL, CONSTRAINT uq_story_confirmation_story_revision UNIQUE (story_id, revision), CONSTRAINT ck_story_confirmation_source_draft CHECK ((source='DRAFT' AND draft_id IS NOT NULL) OR (source='ORIGINAL' AND draft_id IS NULL)))`；索引 `idx_story_confirmation_book ON eb_story_confirmation(book_id, story_id, revision)`。
Interfaces：`@Repository` 构造注入 `JdbcClient`；`findLatestByStory` 按 revision DESC LIMIT 1；`findLatestByBookId` 返回按 story_id 排序的 `List<StoryConfirmation>`（每篇最大 revision）；`appendIfAbsent` 仅唯一键冲突返回 false，其余异常抛出。`FinalStatusView` 与前端文案以 design D2–D6 为准（坏引用不假装未确认、PDF 失败不回退原话）。
Steps：RED 写测试（真实 H2/Flyway 测试配置）：迁移存在、V7 可执行；append + findLatest + findLatestByBookId 只取最新且包含多条、每书独立；同 story/revision 二次返回 false 且旧行不变；非法 source/draftId 约束抛 `DataAccessException`。跑 `-pl eb-infrastructure -am -Dtest=JdbcStoryConfirmationRepositoryTest ...` 看失败。GREEN 实现；提交 `feat(draft): 1.3 持久化最终稿确认记录`。

### 1.4 草稿原子保存（事务与版本冲突）
Files：`server/eb-domain/.../domain/draft/DraftRepository.java`、`server/eb-infrastructure/.../JdbcDraftRepository.java`、`server/eb-infrastructure/.../InMemoryDraftRepository.java`（若在测试目录，以实际 grep 为准）、`JdbcDraftRepositoryTest.java`、`InMemoryDraftRepositoryTest.java`。
Interfaces：`boolean trySave(Draft draft, List<DraftParagraph> paragraphs)`；同 story/version 唯一键冲突返回 false 且不覆盖旧行；段落插入异常时整笔回滚（草稿与段落均无残留）；`save` 行为保持并补 `@Transactional`。
Steps：RED 写冲突返回 false + 旧行不变、重复 version、段落插入失败（通过可控约束/超长字段触发）后 `findById(newId)` 为空且 `findVersions` 无新版本、段落表无残留。直接 new 的测试只验 trySave 冲突；回滚用例必须建带 `DataSourceTransactionManager` + `@EnableTransactionManagement` 与 `JdbcDraftRepository` bean 的小型 Spring 上下文走代理（Ruling：不使用 `TransactionTemplate`，且直接 new 绕过事务代理的回滚断言无效）。跑 `-pl eb-infrastructure -am -Dtest=JdbcDraftRepositoryTest,InMemoryDraftRepositoryTest ...` 看失败。GREEN 实现并全绿；提交 `feat(draft): 1.4 支持草稿原子保存`。

## 2. 成稿人工修订

### 2.1 修订校验与错误码
Files：`ErrorCode.java`（grep 定位）、`DraftService.java`、`DraftServiceTest.java`。
Interfaces：`ErrorCode.DRAFT_VERSION_CONFLICT("EB-40902", 409, ...)`、`FINAL_DRAFT_UNAVAILABLE("EB-40903", 409, ...)`；`public record ParagraphRevision(String text, String sourceQuote)`（可 `ParagraphRevision.java`）；`DraftWithParagraphs revise(String userId, String bookId, String draftId, int baseVersion, String title, List<ParagraphRevision> paragraphs)`。校验顺序（D3）：成员/书/草稿归属 404 `EB-40401`（鉴权先于版本）→baseVersion 等于当前最新（否则 409 `EB-40902`）→标题 strip 后 1..80、段落列表非空、每段非 null、正文非空、由 `DraftParagraph.of` 规范化后 ≤2000、出处 strip 非空且 ≤1000 且逐字出现在所属 `story.content()`（区分大小写，不做 Unicode 归一；否则 400 `EB-40001`）。全部校验在任何 `save/trySave` 之前完成，失败不落库。
Steps：RED 在 `DraftServiceTest` 覆盖上述每类拒绝（非成员+错 baseVersion 仍 404、过期/超新 baseVersion 409、标题空/81 字、null/空段落列表/null 元素、空正文、正文 2001、规范化后 2001、空出处/1001/不在原文/大小写不符、出处前后空白合法存 strip 值）且旧版本/raw story 未变。跑 `-pl eb-application -am -Dtest=DraftServiceTest ...` 看失败。GREEN 实现校验（先让成功路径仍 push 新版本/完整返回，见 2.2）；提交 `feat(draft): 2.1 校验人工修订输入`。

### 2.2 修订成功路径与保存冲突
Files：`DraftService.java`、`DraftServiceTest.java`。
Interfaces：成功生成新不可变版本：`version=base+1`、`generatedBy="manual"`、新 id（UUID）、`createdAt=clock.instant()`、标题为 strip 值、每段新 id、orderNo 从 1 连续；旧版本及 story.content 不变。继承规则：旧稿 `script→needsConfirmation` 建多重集，对每个新段按 `(strip文本, strip出处)` 一对一消耗；命中继承旧标记（出处变化且旧为 true 仍 true 且不额外追加；新提交正文已带标记折叠为一个）；未命中（新增/改写）追加唯一 `[待确认]` 并计入规范化 2000 字上限；无待核对段原样保留正文。`trySave=false` → 409 `EB-40902`。`generate` 保持仅调用既有 `save`。
Steps：RED 增加：合法修订 v2 全字段；重排/删除保留标记；重复旧段只匹配一次（额外副本 true）；改写未核对段、新增段、删标记但文本改变→true 且唯一标记；未确认段仅改出处→true；待确认段原样保留；新段规范化后 2001→400 无落库；旧版可查；baseVersion 对应旧版时以最新版本为准拒绝 409；包装仓储使 trySave=false→409 且不返回成功体。跑 `DraftServiceTest` 看失败。GREEN 实现（`Map<Key,Integer>` 或 `ArrayDeque` 多重集，校验后构造新段再调用 `trySave`；错误消息中文可读定位到第 N 段/字段）；提交 `feat(draft): 2.2 保存人工修订新版本`。

### 2.3 成稿修订接口
Files：`server/eb-presentation/.../presentation/api/DraftController.java`（必要时 `Views.java`）、`DraftControllerTest.java`。
Interfaces：`POST /api/v1/books/{bookId}/drafts/{draftId}:revise`，请求 `{baseVersion,title,paragraphs:[{text,sourceQuote}]}`，响应 `ApiResponse<DraftView>`；`baseVersion` 用 `Integer` 显式判空 `BusinessException(ErrorCode.VALIDATION_FAILED, "基准版本不能为空")`；DTO `record ReviseDraftRequest(Integer baseVersion,String title,List<ParagraphRequest> paragraphs)` 可放控制器内。
Steps：RED 在 `DraftControllerTest` 用真实登录/建书夹具覆盖：成功返回 200/version=2/generatedBy=manual；错误 baseVersion→409 `EB-40902`；非法段落/出处→400 `EB-40001`；非成员→404 `EB-40401`；缺失 baseVersion/非数字→400；未登录→401 现状。跑 `-pl eb-presentation -am -Dtest=DraftControllerTest ...` 看失败。GREEN 实现端点与映射并全绿；提交 `feat(draft): 2.3 提供成稿修订接口`。
（执行 Ruling：沿用 `DraftControllerTest` 既有的 standalone MockMvc + mock `DraftService`/`CurrentUserResolver` 切片，不新起真实登录/建书夹具 —— 该测试类即切片风格，真实安全过滤与整链由既有 auth 测试及后续全链 E2E 覆盖；错了的代价：本任务单测不独立证明真实安全链 401，需全链验收兜底。）

## 3. 最终稿确认、状态查询与接口

### 3.1 FinalSelectionService.confirm 与内存仓储
Files：新增 `server/eb-application/.../application/draft/FinalSelectionService.java`、`ResolvedFinal.java`，测试目录新增 `InMemoryStoryConfirmationRepository.java`、`FinalSelectionServiceTest.java`。
Interfaces（按 design D2）：`FinalSelectionService(BookRepository,StoryRepository,DraftRepository,StoryConfirmationRepository,Clock)`；`FinalStatus confirm(String userId,String bookId,String storyId,FinalSource source,String draftId)`。顺序：成员/书/故事归属 → 404 `EB-40401`；source null→400 `EB-40001`；ORIGINAL 带非空白 draftId→400，DRAFT 缺/空白 draftId→400；DRAFT 草稿不存在、错书/错故事或段落为空→404 `EB-40401`。读最新记录；同选择（ORIGINAL 对 ORIGINAL，DRAFT 对同 draftId）→直接返回当前状态不追加；否则循环 `findLatestByStory` 重读，候选 `revision = 1 + (latest==null?0:latest.revision)`，`appendIfAbsent` 成功返回状态，`false` 说明并发已推进，重读后继续（有限并发下必然推进，不设冲突次数上限/不映射为 409）；每次重试基于新 latest。
Steps：RED 在 `FinalSelectionServiceTest` 写内存仓储（插入顺序、拒绝重复、读取全部）覆盖：确认 DRAFT v1→status revision1/draftId/version/confirmedBy/Clock；重复确认幂等且记录数不变；DRAFT v1→ORIGINAL→DRAFT v1 三条 revision 1/2/3 且旧记录原样；确认 v1 后新建 v2 不改生效，确认 v2 才 revision+1；ORIGINAL draftId=null；并发包装仓储 appendIfAbsent 前两次 false 后 true，最终 revision 为观察到最大 +1 且无覆盖；非法 source/draftId 组合 400、借错草稿/非成员/未知故事 404 且无记录；DRAFT 无段落 404。跑 `-pl eb-application -am -Dtest=FinalSelectionServiceTest ...` 看失败。GREEN 实现 confirm + 内存仓储；提交 `feat(draft): 3.1 支持最终稿确认`。

### 3.2 最终稿列表与预览解析
Files：`FinalSelectionService.java`、`FinalSelectionServiceTest.java`。
Interfaces：`List<FinalStatus> list(String userId,String bookId)` 按 `stories.findByBookId` 顺序每篇一条；`ResolvedFinal resolveForPreview(Story story)`；`ResolvedFinal(String title,List<String> paragraphs,boolean confirmed,FinalSource source,String draftId,Integer draftVersion,int revision)` 防御性复制段落不可变；`list` 对坏 DRAFT 引用（记录 DRAFT 但草稿缺失/书或讲述不符/段落空）返回 `confirmed=false, source=DRAFT, draftId=原值, draftVersion=null, revision/confirmedBy/confirmedAt 保留` 不抛异常；无记录→`FinalStatus.unconfirmed`；`resolveForPreview`：无记录→`title=storyTitle(story), paragraphs=List.of(story.content())`（原话非空现状），`confirmed=false`；ORIGINAL→原文同法 `confirmed=true, source=ORIGINAL, draftVersion=null`；有效 DRAFT→该版 `draft.title()` 与顺序 `paragraph.text()` 列表 `confirmed=true, draftVersion=draft.version`；坏引用或空段落列表抛 `BusinessException(ErrorCode.FINAL_DRAFT_UNAVAILABLE, "已确认的成稿暂不可用，请重新确认")` 409 `EB-40903`。`list` 与 `resolveForPreview` 只读不追加。
Steps：RED 扩展测试覆盖：未确认 list 不写记录；多篇顺序；确认 v1 后 v2 新草稿不自动替换；坏引用 list 与预览分支（缺失/错属/无段落）分别不抛/抛 409 `EB-40903`；确认草稿/原话/未确认 resolve 正确、原话含原始文本换行保留单段、防御性复制、调用前后记录数/时间/revision 不变。跑 `FinalSelectionServiceTest` 看失败。GREEN 实现并全绿；提交 `feat(draft): 3.2 查询最终稿状态并解析预览稿`。

### 3.3 最终稿接口与视图
Files：新增 `server/eb-presentation/.../presentation/api/FinalController.java`，修改 `Views.java`，新增 `FinalControllerTest.java`。
Interfaces：`Views.FinalStatusView` 字段 `storyId, confirmed, source, draftId, draftVersion, revision, confirmedBy, confirmedAt` + `of(FinalStatus)`；`PUT /api/v1/books/{bookId}/stories/{storyId}/final` body `{source:"DRAFT"|"ORIGINAL", draftId?}`；`GET /api/v1/books/{bookId}/finals` 返回 `ApiResponse<List<FinalStatusView>>`。source 用字符串严格 `FinalSource.valueOf`，null/空/小写/未知 400 `EB-40001`；ORIGINAL 时空白 draftId 归一 null、非空白 400；DRAFT 空白/缺失 400。注入 `FinalSelectionService` 与 `CurrentUserResolver`。
Steps：RED `FinalControllerTest` 覆盖 GET/PUT 200 与字段、未确认默认、重复确认幂等 revision 不变、DRAFT→ORIGINAL→旧 DRAFT 递增、404 非成员/故事错属/草稿错属、400 source null/小写/未知/DRAFT 缺 draftId/ORIGINAL 带 draftId、未登录 401、坏引用 GET 仍 200 且 confirmed=false。跑 `-pl eb-presentation -am -Dtest=FinalControllerTest ...` 看失败。GREEN 实现并全绿；提交 `feat(draft): 3.3 提供最终稿确认与查询接口`。

## 4. 预览装配、段落排版与端到端

### 4.1 预览按最终稿选择装配
Files：`server/eb-application/.../application/render/PreviewStory.java`、`PreviewService.java`、`PreviewStoryTest.java`（若需）、`PreviewServiceTest.java`；`server/eb-infrastructure/.../config/ApplicationConfig.java`；同步所有 `new PreviewService`/`new PreviewStory` 调用点。
Interfaces：`PreviewStory(String title, int photoCount, List<String> paragraphs)` 或 `(String title,List<String> paragraphs,int photoCount)` 以设计 D4 为准；紧凑构造防御复制并拒空标题/空段落列表/空段；`PreviewService(BookRepository,StoryRepository,OutlineRepository,FinalSelectionService,PreviewRenderer)`；`toPreviewChapter` 逐篇调用 `finals.resolveForPreview(story)` 并映射为 PreviewStory。`ApplicationConfig` 注册 `StoryConfirmationRepository` bean（若 `JdbcStoryConfirmationRepository` @Repository 自动扫描则只注册 `FinalSelectionService` 与新的 `PreviewService` 并确认无歧义）。
Steps：RED 改造 `PreviewServiceTest`（fixture 仓储 + 真实 `FinalSelectionService` + 捕获 renderer）覆盖：未确认原话、确认 ORIGINAL 仍原话、确认 DRAFT v2 用该版标题与全部段落且不混旧版/原话、无目录先 404 `EB-40402` 不解析坏引用、坏引用 409 `EB-40903` 且 renderer 未调用、非成员 404、调用前后确认记录数/revision/时间不变；同步 `PreviewStory` 契约测试。跑 `-pl eb-application -am -Dtest=PreviewServiceTest ...` 看失败（实现需等 4.2 之前渲染器按段落处理，若旧渲染器签名依赖旧 PreviewStory 可先以纯单段拼接临时兼容编过但断言仍失败）。GREEN 实现 PreviewStory/PreviewService/配置（渲染器源码位置用 grep 定位，接口优先不改包）；提交 `feat(book-render): 4.1 预览按最终稿选择装配`。

### 4.2 PDF 段落排版
Files：grep `class PdfBoxPreviewRenderer` 定位（预计 `server/eb-application/.../application/render/PdfBoxPreviewRenderer.java` 或 `eb-infrastructure`），修改 `PdfBoxPreviewRendererTest.java`。
Interfaces：仅消费段落列表；按 `\r\n|\r|\n` 拆逻辑行 `split(regex,-1)` 保留空行与顺序；每逻辑行按既有 wrap 折行；段末固定 `PARAGRAPH_GAP` 与行距 `BODY_LEADING` 区分；跨页时不在页首页尾写空距。
Steps：RED 在 `PdfBoxPreviewRendererTest` 用 `PDFTextStripper` 捕获带坐标文本：三段顺序与文本、段内换行另起行、相邻段首行纵向间距显著大于段内行距、短段不并同一行、空行保留、长段折行后下一段基线/间距、连续多段跨页无页首页尾多余空距不丢文本、PreviewStory 空段抛 `IllegalArgumentException`。跑 `-pl <renderer模块> -am -Dtest=PdfBoxPreviewRendererTest ...` 看失败。GREEN 实现并全绿；提交 `feat(book-render): 4.2 按段落与固定段距排版`。

### 4.3 服务端 HTTP E2E
Files：`server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/DraftE2ETest.java`、`PreviewE2ETest.java`（及夹具）。
Interfaces：真实 H2/Flyway/HTTP；PDFBox `Loader.loadPDF(bytes)` 提取文本检查。
Steps：RED 扩展 `DraftE2ETest` 生成→revise v2→GET versions 旧版仍可查→GET 旧版内容不变；`PreviewE2ETest` 真实接口生成→修订 v2（标题/段落含唯一标记 A，v1 含唯一标记 B，v2 三段含段内换行）→确认 v2→POST 预览 200 PDF：文本含标题与原话独有内容不在、v2 三段全在且 v1 独有 B 不在；切回 ORIGINAL 后恢复原话不含 A；坏草稿引用（用 JdbcClient 构造指向缺失草稿的确认记录）→409 JSON `EB-40903`、Content-Type 非 PDF、无原文/旧版标记；预览前后 `eb_story_confirmation` 行数与 revision 不变。跑 `-pl eb-bootstrap -am -Dtest="DraftE2ETest,PreviewE2ETest" ...` 看失败。GREEN 修集成问题（保持契约不回退），复跑通过；提交 `test(draft): 4.3 验证修订与预览入书端到端`。

## 5. 前端成稿页与预览页

### 5.1 前端类型、客户端与状态纯函数
Files：`app/src/api/types.ts`、`app/src/api/client.ts`、新增 `app/src/lib/finalSelection.ts`、`app/src/lib/finalSelection.test.ts`。
Interfaces：`FinalSource`, `FinalStatus`, `ParagraphRevision { text; sourceQuote }`, `ReviseDraftPayload { baseVersion; title; paragraphs }`；client 方法 `reviseDraft(bookId,draftId,payload): Promise<Draft>`、`confirmFinal(bookId,storyId,{source,draftId?}): Promise<FinalStatus>`、`listFinals(bookId): Promise<FinalStatus[]>`，路径参数用 `encodeURIComponent`。lib：`type FinalBucket='draft'|'original'|'unconfirmed'|'unavailable'`、`classifyFinal(final)`、`finalSourceSummary(finals): Record<FinalBucket,number>`、`isDraftSelected(final|undefined,draftId|undefined): boolean`、`needsPendingAcknowledgement(draft|null): boolean`、`buildRevisePayload(draft,title,paragraphs): ReviseDraftPayload`（不改输入、baseVersion=draft.version）。
分类：confirmed&&DRAFT→draft；confirmed&&ORIGINAL→original；!confirmed&&source null/ORIGINAL→unconfirmed；!confirmed&&source DRAFT→unavailable；坏草稿不计入暂按原话。`isDraftSelected` 必须 confirmed&&DRAFT&&draftId 相等。
Steps：RED `finalSelection.test.ts`（Vitest）覆盖四类/混合计数/ORIGINAL 未确认归 unconfirmed/坏草稿 unavailable 不混入 unconfirmed/旧版 false/null 草稿/0段/needsPendingAcknowledgement/构造 payload 深拷贝不改原数组。跑 `cd app; pnpm test -- src/lib/finalSelection.test.ts` 看失败。GREEN 实现，`pnpm build` 类型检查通过；提交 `feat(draft): 5.1 补充最终稿前端接口与状态函数`。

### 5.2 成稿页三标签与确认流
Files：`app/src/views/DraftView.vue`（可选拆分 `FinalStatusPanel.vue`）、样式入口、新增 `app/e2e/desktop/draft-final.spec.ts`；联调时发现 Vite 代理会把 `PUT` 的非简单请求预检交给 Spring CORS，实际实现同步 `server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/web/WebConfig.java` 的 `allowedMethods` 加 `PUT`，`CorsConfigTest` 加预检用例（先 RED 再 GREEN，重新打包后端 jar）。
Interfaces：testids `draft-tabs/tab-candidates/tab-confirmed-draft/tab-confirmed-original/ack-pending-confirmations/confirm-draft/confirm-original/confirmation-error/current-final-badge/confirmed-draft-version/confirmed-original-panel`；沿用 `generate-draft/draft-version/draft-paragraph/draft-quote`。onMounted 并行/依次加载 stories+finals，切讲述加载 versions 并选最新。三标签名称精确「候选草稿」「已确认入书」「已确认使用原话」；已确认入书仅当 final.confirmed&&DRAFT 展示具体草稿版本与确认信息；坏引用 unavailable 显示「已确认成稿不可用，请重新确认」；未确认不冒充已确认。确认草稿：仅最新版可确认；`needsPendingAcknowledgement(draft)` 为真时必须勾选 `ackPending` 才启用 `confirm-draft`，否则禁用并提示「请先对照原文核对这一版」；调用 `confirmFinal(...DRAFT,draftId)` 成功后刷新 finals、显示徽标并给出已确认提示；`confirm-original` 在已确认原话标签及无草稿时可用，成功后刷新状态；切版本/重载/保存新版本重置 ack；失败错误内联 `confirmation-error` 保留。
Steps：RED 写 Playwright `draft-final.spec.ts` 部分场景：三标签可见切换、待确认未勾选禁用→勾选确认成功→徽标/已确认入书、切原话确认；先按实际脚本启动（重建后端 jar 后 `pnpm exec playwright test e2e/desktop/draft-final.spec.ts --project=desktop`）看失败。GREEN 实现界面并扩展 spec 全绿、`pnpm test`/`pnpm build` 通过；提交 `feat(draft): 5.2 成稿页支持最终稿确认`。

### 5.3 成稿页编辑、保存新版本与冲突重载
Files：`DraftView.vue`（可选子组件）、样式、`app/e2e/desktop/draft-final.spec.ts`。
Interfaces：testids `edit-draft/draft-edit-title/draft-edit-text/draft-edit-quote/draft-edit-remove/draft-edit-add/save-draft-revision/cancel-draft-edit/reload-draft/draft-not-selected-hint`。非最新版本禁用编辑并提示「历史上版本只读，请切到最新版再编辑」；编辑缓冲从当前 draft 深拷贝，不直接改展示；增删段、改正文/出处/标题，提交时用 `buildRevisePayload(draft,title,paragraphs)` 调 `reviseDraft(bookId,draft.id,payload)`；保存成功设新草稿、退出编辑、清 ack、`loadVersions()`；若新版本生成时旧版仍被选中，显示 `draft-not-selected-hint`（新版本尚未入书，不自动 confirm）；409 `EB-40902` 显示后端 message「成稿已有更新版本，请重新载入」与 `reload-draft`，点击后重新拉版本选最新、退出编辑、清 ack/错误，绝不把失败稿算新版本；取消还原；400 保留缓冲显示原因。前端不自行追加待确认标记，展示后端返回。
Steps：RED 扩展 `draft-final.spec.ts` 覆盖：编辑标题与段落（含新增/删除/改出处）保存出 v2 且旧 v1 可查；生成时若 v1 已确认则 v2 后出现未入书提示，确认新版后生效；拦截 `POST **/drafts/*:revise` 返回 409（仅模拟冲突请求）→冲突提示与 `reload-draft` 可见、当前版本/已确认状态不变、点重载后缓冲区清空取最新。先跑同一 Playwright 看失败。GREEN 实现并全绿；重建后端 jar（若未改后端无需）跑同一用例及 `pnpm build`；提交 `feat(draft): 5.3 成稿页支持修订与冲突处理`。

### 5.4 预览页最终稿来源统计与失败清理
Files：`app/src/views/PreviewView.vue`、`app/src/lib/finalSelection.ts`（如需）、新增 `app/e2e/desktop/preview-final.spec.ts`（或复用 5.2 夹具）。
Interfaces：testids `final-source-summary/final-count-draft/final-count-original/final-count-unconfirmed/final-count-unavailable`（无坏引用可隐藏）+ 既有 `render-preview/download-pdf/preview-pages`。onMounted 调 `listFinals` 并显示汇总；显示「已确认成稿 N 篇」「使用讲述原话 M 篇」「尚未确认，暂按原话 K 篇」，unavailable>0 显示独立告警「有确认成稿不可用，重新生成会失败，请回成稿页重新确认」；不把坏引用算暂按原话。render 时先清旧 PDF（revoke blob、blobUrl 置空、pages=0）再请求；成功设置 blob/pages 并刷新 finals；失败显示 Error.message，EB-40903 显示后端可操作提示，不回退原话；onBeforeUnmount 释放 blob。页眉口径改为「按当前最终稿选择生成校对预览，修改后需重新生成」并去掉「精装预览」；空态提示「每次生成都会按当前最终稿选择重排；改了成稿或确认选择后，再点一次生成」。
Steps：RED 写 `preview-final.spec.ts` 覆盖混合状态计数（真实接口建两篇以上/或 UI 流程产生已确认草稿+原话+未确认；至少断言草稿确认后重生成计数变化且页数≥1、PDF 下载可见）、坏引用 409 错误清除旧 PDF。坏引用可通过 page.route 拦截 preview 返回 409 `EB-40903`（或真实构造）并先成功生成一次，断言 `preview-pages` 隐藏/旧下载不可用且错误可见。先跑看失败。GREEN 实现并全绿；提交 `feat(book-render): 5.4 预览页展示最终稿来源并清理失败预览`。

## 6. 全链回归与文档

### 6.1 全链与移动端回归
Files：`app/e2e/desktop/full-chain.spec.ts`（必要时夹具），确保现有移动端用例不回归。
Steps：RED 扩展桌面全链为「生成成稿→编辑保存新版（保留旧版）→若有 pending 勾选核对→确认成稿→预览显示已确认成稿并生成/下载 PDF→改选原话→预览恢复来源计数并重新生成」；真实 UI 操作不 mock API，下载断言 PDF 非空/content-type，页数可见。重建后端 jar 后运行该用例看新增断言失败（若旧流程改变导致既有断言需同步，保持原验收目标）；GREEN 修 UI/测试选择器；提交 `test(book-render): 6.1 覆盖成稿到预览全链`。最后跑 `cd app; pnpm e2e`（含 mobile 项目）确认全绿；若移动端已有用例失败，定位是否本次回归并修复，补测后单独提交。

### 6.2 文档同步
Files：`README.md`、`ROADMAP.md`、`docs/04-数据模型与接口契约.md`、`docs/05-AI能力设计.md`；核对 `openspec/changes/connect-drafts-to-preview/tasks.md` 勾选。
Steps：先跑 `python scripts/check_links.py` 基线；按实际实现结果更新：README 当前状态与测试数（以最终实际为准，不编造）、ROADMAP 成稿修订/最终稿确认/预览入书条目、docs/04 增补 V7 与三端点及错误码口径（确认只追加/同选择幂等/改选追加 revision/坏引用 409）、docs/05 成稿实现进度（人工修订/待确认/最终稿选择已落地，事实自动校验仍未做）。核对文档链接及无商业化文案、P1 不把 ASR 写入主流程。使 tasks.md 所有复选框与完成情况一致；`python scripts/check_links.py` 0 坏链；提交 `docs(connect-drafts-to-preview): 6.2 同步成稿确认契约与进度`。（已完成：README 289 测试、ROADMAP 两条成稿/预览入书与 E2E 更新、docs/04 §4.12 与实现口径注记、docs/05 实现进度与未做项；`python scripts/check_links.py` → files 185 bad 0。）

### 6.3 全量质量门禁与收尾
Files：仅 `openspec/changes/connect-drafts-to-preview/tasks.md`（勾选）及必要验证记录；修复失败须回到对应任务补 RED→GREEN。
Steps：运行 `openspec validate connect-drafts-to-preview --strict`、`openspec status --change connect-drafts-to-preview --json`、`openspec instructions apply --change connect-drafts-to-preview --json` 确认 20/20；`cd server; ./mvnw.cmd -B verify`；`cd app; pnpm test; pnpm build; pnpm e2e`（按实际脚本）；`python scripts/check_links.py`；`git status --short`；检查无新增依赖、无主规格手改、`openspec/specs/**` 未改。按 `requesting-code-review` 做一次分支评审（可用 subagent 则派发，否则等价人工清单并声明自查弱于独立评审），修复 Critical/Important（必须 RED→GREEN 再全量测试）；勾选全部任务并提交 `chore(connect-drafts-to-preview): 6.3 记录全量验证结果`（不提交日志/构建产物）。向用户报告真实证据与未决风险，停在不合并/不推送/不归档，等待用户选择。

## 依赖关系与执行方式

- 1.1→1.3/1.4；1.2→1.4/2.1；2.1→2.2→2.3；3.1→3.2→3.3；3.1/3.2→4.1（依赖 1.3/1.4）；4.1→4.2→4.3；5.1→5.2→5.3→5.4→6.1；6.2/6.3 最后。
- 本会话按 Native/Inline 单线程顺序执行，不并行修改共享文件；每任务后勾选 tasks.md 对应 `- [x]` 并提交；若命令输出过长只保留关键行。工作记录在 `.superpowers/sdd/2026-12-15-connect-drafts-to-preview/progress.md`（git-ignored）。

## 评审与修复记录（6.3 期间）

- 独立评审（read-only subagent）结论：`With fixes`，无 Critical；Important 三项与 Minor 若干。
- I1 鉴权先于语法校验：`DraftService.revise` 的 `baseVersion` 改为 `Integer`，控制器不再提前校验；`FinalSelectionService.confirm` 改接收原始 `String source`，先成员/书/讲述归属再解析。`DraftControllerTest`、`FinalControllerTest`、`DraftServiceTest`、`FinalSelectionServiceTest`、`DraftE2ETest` 补测；先跑出非成员畸形请求得到 400 的 RED，再 GREEN 为 404 `EB-40401`。Ruling：来源语法解析/`baseVersion == null` 仍属请求校验，但延后到归属校验之后执行，否则会向非成员泄露校验差异，违背 spec 的 404 要求。
- I2 预览全书口径一致：`PreviewService.render` 在目录校验后、装配前解析 `stories.findByBookId(bookId)` 的全部讲述（含未入目录者），构建 `previewById` 再按目录取用；任一坏草稿引用 409 `EB-40903`。`PreviewServiceTest` 与 `PreviewE2ETest` 补目录外坏引用用例；先 RED（未抛/成功渲染 PDF）再 GREEN。Ruling：spec 的「预览页汇总每篇讲述来源」与坏引用不回退要求按全书范围执行，避免目录外失效确认稿既不告警又成功出 PDF 的矛盾。
- I3 待核对勾选文案精确为「已对照原话核对这一版」（`DraftView.vue`），`draft-final.spec.ts` 增加无障碍名称与 `[待确认]` 独立说明断言。
- Minor 修复：编辑标题 `maxlength=80`；修订成功后新版本立即并入本地版本列表，后续列表刷新失败只提示「版本列表暂未刷新」而不丢已保存版本；`PreviewView.vue` 卸载时置 `disposed` 并释放 blob，忽略在途刷新/渲染结果，渲染失败仍刷新来源汇总但不覆盖 409 文案；`preview-final.spec.ts` 坏引用用例同时 mock `GET /finals` 与 `POST :render-preview`，使前端测试契约自洽，真实后端坏引用由 `PreviewE2ETest` 覆盖。未修 Minor：`confirmedBy` 直接显示 UUID（未接成员姓名接口）；`JdbcDraftRepository.trySave` 的 PostgreSQL 冲突回滚语义仅 H2 验证，部署时需真库复验；`scripts/check_links.py` 对非 UTF-8 文件仅告警跳过（既有工具行为，不在本 change 扩大范围）。
- 评审后全量证据：`cmd /c "mvnw.cmd -B verify"` → BUILD SUCCESS，surefire 55 个测试类 289 tests / 0 failures / 0 errors / 0 skipped；`$env:npm_config_manage_package_manager_versions='false'; pnpm test` → 5 files / 26 tests passed；`pnpm build` → 通过；`pnpm exec playwright test --reporter=line` → 24 passed (1.5m)；`python scripts/check_links.py` → files 185 bad 0；`git diff --check` 通过；`openspec validate connect-drafts-to-preview --strict` 成功；`openspec status` 20/20 完成。
