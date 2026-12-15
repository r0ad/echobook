# Design: connect-drafts-to-preview

## Context

现在「生成成稿」只把结构化草稿落进 `eb_draft` / `eb_draft_paragraph`，成稿页只能只读查看；预览服务则始终拿 `story.content` 当正文装配 `PreviewStory`。用户无法修订草稿、无法明确表示「最终用哪一版入书」，PDF 也就无法反映校对结果。

本次把两个已有能力接起来：

- `draft`：在生成草稿之外，允许人工修订成不可变的新版本，并允许作者对每段讲述追加一次「最终稿选择」。
- `book-render`：预览只读地遵循最终稿选择；选中的草稿缺失或不属于该讲述时明确失败，不悄悄回退到原话；草稿正文按段落排版，而不是拼接成一大段。

约束沿用现有架构：领域层不依赖 Spring，应用服务纯 Java 可测，JDBC 仓储在基础设施层，控制器只做鉴权解析与视图映射；前端 Vue 3 + Element Plus，不新增依赖。数据库迁移继续放在 `server/eb-infrastructure/src/main/resources/db/migration/`，当前最新为 V6，下一个是 V7。

## Goals / Non-Goals

**Goals**

- 每次人工修订生成新版本（`baseVersion + 1`、`generatedBy = "manual"`），旧版本、原讲述内容永不覆盖。
- 校验人工修改的每段出处必须逐字来自原文；服务端统一维护 `[待确认]` 标记，不信任客户端传入的布尔值。
- 用追加式记录表达「最终稿选择」，同一选择重复提交幂等，换选择产生新 revision；确认只影响预览，不改写草稿或讲述。
- 预览按确认结果装配：确认草稿用该草稿版本的标题与段落；使用原话或尚未确认时用讲述原文；坏引用明确 `409 EB-40903`。
- PDF 保留段落边界、段内换行与可辨识段间距。
- 成稿页可编辑、保存、确认、切换标签；预览页展示来源统计并重新生成。

**Non-Goals**

- 不做任意自由创作或富文本；不改变 AI 生成器的提示、模型与重试策略。
- 不提供删除/撤销确认记录；改选通过追加新 revision 完成。
- 不改讲述正文、目录结构或版式/字体/分页算法；不做印刷生产与商业化能力。
- 不引入新的前端测试库、PDF 解析库或服务端依赖。

## Decisions

### D1. 最终稿选择是只追加的独立记录

新增领域类型（`server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/`）：

```java
public enum FinalSource { ORIGINAL, DRAFT }

public record StoryConfirmation(
    String id, String bookId, String storyId, int revision,
    FinalSource source, String draftId, String confirmedBy, Instant confirmedAt) {}

public record FinalStatus(
    String storyId, boolean confirmed, FinalSource source, String draftId,
    Integer draftVersion, int revision, String confirmedBy, Instant confirmedAt) {}
```

`StoryConfirmation` 紧凑构造器强制：`revision >= 1`、`source` 非空；`source == DRAFT` 时 `draftId` 非空，`source == ORIGINAL` 时 `draftId == null`。一条确认只追加，不做 in-place 更新。

新增 `StoryConfirmationRepository`（同包）：

```java
Optional<StoryConfirmation> findLatestByStory(String storyId);
List<StoryConfirmation> findLatestByBookId(String bookId);
boolean appendIfAbsent(StoryConfirmation confirmation);
```

`appendIfAbsent` 插入成功返回 `true`；仅当 `(story_id, revision)` 唯一约束冲突时返回 `false`，其他数据库错误照常抛出。这样「读最新 revision → 尝试追加 → 冲突重读」的并发控制留在应用服务，JDBC 实现不承载业务决策。

**存储（V7 迁移）**：新增 `eb_story_confirmation`：`id VARCHAR(36) PRIMARY KEY`、`book_id VARCHAR(36) NOT NULL`、`story_id VARCHAR(36) NOT NULL`、`revision INT NOT NULL`、`source VARCHAR(16) NOT NULL`、`draft_id VARCHAR(36) NULL`、`confirmed_by VARCHAR(36) NOT NULL`、`confirmed_at TIMESTAMP NOT NULL`；约束 `UNIQUE(story_id, revision)` 与检查约束「DRAFT 必须有 draft_id，ORIGINAL 必须为 NULL」；索引 `(book_id)`。保留 `book_id` 冗余列让按书取最新记录无需回表 stories。H2（dev/测试）与 PostgreSQL 均支持这些标准 DDL。

**方案取舍**

- 不采用「给 eb_draft 加 is_final + active 标志」：那需要改旧记录或引入可变指针，违背不可变、可追溯目标，也容易让并发确认互相覆盖。
- 不采用「每个 story 一行 upsert」：看不出确认历史，且无法验证只追加语义。
- 以 `(story_id, revision)` 唯一键做乐观并发控制，不引入悲观行锁或应用内锁（多实例下无效）。

`JdbcStoryConfirmationRepository`（用 `JdbcClient`，与现有 JDBC 仓储一致）：`findLatestByStory` 按 `revision DESC LIMIT 1`；`findLatestByBookId` 用 `JOIN (SELECT story_id, MAX(revision) ... WHERE book_id = :bookId GROUP BY story_id)` 取每篇讲述最大 revision，按 `story_id` 排序；`appendIfAbsent` 在 `JdbcClient.sql(...).update()` 外层仅捕获唯一键对应的 `DuplicateKeyException` 返回 `false`。

### D2. 最终稿状态与预览解析

新增应用服务 `io.r0ad.echobook.application.draft.FinalSelectionService`（构造参数：`BookRepository`、`StoryRepository`、`DraftRepository`、`StoryConfirmationRepository`、`Clock`）：

```java
List<FinalStatus> list(String userId, String bookId);
FinalStatus confirm(String userId, String bookId, String storyId, FinalSource source, String draftId);
ResolvedFinal resolveForPreview(Story story);
```

`ResolvedFinal(String title, List<String> paragraphs, boolean confirmed, FinalSource source, String draftId, Integer draftVersion, int revision)` 放在同包，仅供预览装配使用。

**状态语义**

- 无确认记录：`confirmed=false, source=null, draftId=null, draftVersion=null, revision=0`，其余为 `null`。
- 最新记录为 `ORIGINAL`：`confirmed=true, source=ORIGINAL, draftVersion=null`。
- 最新记录为 `DRAFT` 且草稿存在、`draft.storyId == storyId`、`draft.bookId == bookId`、段落列表非空：`confirmed=true, draftVersion=draft.version`。
- 最新记录为 `DRAFT` 但草稿不存在、归属不符或没有段落：`list` 不抛 500，返回 `confirmed=false, source=DRAFT, draftId=原值, draftVersion=null`，保留 `revision/confirmedBy/confirmedAt` 供页面解释；`resolveForPreview` 抛 `BusinessException(ErrorCode.FINAL_DRAFT_UNAVAILABLE, "已确认的成稿暂不可用，请重新确认")`（HTTP 409，`EB-40903`）。

`confirmed` 是「存在有效的最终稿选择（可用于预览）」：原话选择恒有效；草稿选择要草稿可解析且段落非空才为 true。未确认时 `revision = 0`，但已确认原话也有 `revision >= 1`，前端不能仅用 `revision > 0` 判定入书。

**选择算法**：先 `books.isMember(bookId, userId)`（否则 404 `EB-40401`），再取 `story` 并校验 `story.bookId == bookId`（否则 404）。`ORIGINAL` 的 `draftId` 必须为空/null（响应不含该字段即可）；`DRAFT` 必须能 `drafts.findById(draftId)`、草稿属于同一 book/story 且至少有一段，否则 404 `EB-40401`；非法 source/缺失 draftId 返回 400 `EB-40001`。随后循环：

1. 取最新记录；若其选择与请求相同（ORIGINAL 对 ORIGINAL；DRAFT 对同 draftId），直接返回该状态，**不追加**。
2. 否则构造 `revision = 1 + (latest == null ? 0 : latest.revision)`、服务端生成 UUID、`confirmedBy = userId`、`confirmedAt = clock.instant()` 的候选记录，调用 `appendIfAbsent`。
3. 成功则返回解析后的状态；返回 `false` 说明有并发追加，重读最新记录继续循环。每次失败都对应别人已成功追加一个 revision，因此有限并发下必然推进，且不会覆盖或丢记录。

**预览解析**：`resolveForPreview` 对无记录或 `ORIGINAL` 返回标题 `storyTitle(story.content())` 与 `List.of(story.content())`，`confirmed` 分别 false/true；对有效 `DRAFT` 返回 `draft.title()` 与按 `paragraphs` 顺序的 `paragraph.text()` 列表；对坏引用或空段落列表抛 `EB-40903`。解析是只读的，不追加确认记录、不改时间戳。

### D3. 人工修订：版本、出处与待确认标记

修订放在 `DraftService`（不新增依赖），新增：

```java
DraftWithParagraphs revise(
    String userId, String bookId, String draftId, Integer baseVersion, String title,
    List<ParagraphRevision> paragraphs)

public record ParagraphRevision(String text, String sourceQuote) {}
```

**处理顺序**

1. 取 `draft = drafts.findById(draftId)`（不存在 404），再取 `story = stories.findById(draft.storyId)`；要求 `books.isMember(bookId, userId)`、`draft.bookId == bookId`、`story.bookId == bookId`、`draft.storyId == story.id`，否则 404 `EB-40401`（不泄露他人资源）。鉴权先于版本与内容校验；`baseVersion == null` 由控制器原样传入 `Integer`，在归属校验之后才判 400，避免非成员用畸形请求探测资源。
2. `baseVersion == null` → 400 `EB-40001`；`baseVersion != draft.version` → 409 `EB-40902`（`DRAFT_VERSION_CONFLICT`，消息「成稿已有更新版本，请重新载入」）。
3. 整笔校验（不自动修正、不截断、不跳段）：
   - 标题 `strip()` 后长度 1..`Draft.MAX_TITLE_LENGTH`(80)。
   - 段落列表非空；每个元素非 null；正文 `strip()` 非空且原文出处 `strip()` 非空、长度 ≤ `DraftParagraph.MAX_QUOTE_LENGTH`(1000)。
   - `story.content().contains(sourceQuote.strip())` 必须为 true（逐字匹配、区分大小写，仅忽略首尾空白；不做同义改写、模糊匹配或空白归一化）。
   - 任一失败抛 `BusinessException(ErrorCode.VALIDATION_FAILED, <可读原因>)` → 400 `EB-40001`，不落任何版本。
4. **判定每段待确认**（只信服务端）：
   - 把所选 `draft` 版本的段落做成多重集合，键为 `(text, sourceQuote)`（两者均已去首尾空白）。
   - 按提交顺序逐段：若多重集合中存在未使用的相同键，消耗一条并沿用它的 `needsConfirmation`（改顺序、删除后自然消失）；否则为 `true`（新增段落、改了正文或改了出处都算人工新增/改写）。
   - 被改写的旧待确认段即使用户删掉标记也得不到匹配 → 仍为 `true`。旧未确认段的出处被改到另一句也不匹配 → 变 `true`。
5. **规范化正文标记**：`needsConfirmation == true` 时，正文末尾必须**正好一个** `[待确认]`。在 `DraftParagraph` 增加公共静态方法 `normalizeForConfirmation(String text, boolean needsConfirmation)`，由 `of(...)` 与修订共用：先对 `strip()` 后文本反复去掉尾部空白 + `[待确认]`，再追加一次 `[待确认]`；`false` 时原样返回。规范化后再检查正文长度 ≤ `DraftParagraph.MAX_TEXT_LENGTH`(2000)（标记计入长度）。这修正了现有 `of` 只补不折叠的边界情况。
6. 构造 `Draft`：新 UUID、同 `bookId/storyId`、`version = base.version + 1`、标题 `strip()`、`status = DRAFT`、`generatedBy = "manual"`、`createdAt = now`；段落用新 UUID、`orderNo` 从 1 连续递增、新 `draftId`、`createdAt = now`，`DraftParagraph.of` 规范化。使用注入的 `Clock`。
7. 通过 `DraftRepository` 新增方法 `boolean trySave(Draft draft, List<DraftParagraph> paragraphs)` 原子保存草稿行与全部段落行；返回 `false`（同 story/version 已存在）映射为 409 `EB-40902`。成功返回新 `DraftWithParagraphs`。

**仓储与事务**

- `JdbcDraftRepository` 继续使用 `JdbcClient`；`trySave` 标 `@Transactional`：先插入 `eb_draft`，仅该插入的唯一键冲突捕获为 `false`；随后逐段插入，若段落失败异常上抛，整个事务回滚（不留下半份草稿）。现有 `save` 同样补 `@Transactional`，行为保持；生成路径继续使用 `save`，但其重复版本冲突按现有错误处理，不改变生成器行为。仓储作为 `@Repository` bean 运行时由 Spring 代理事务；直接 `new` 的普通单元测试不受事务代理保护，段落失败回滚用例必须通过带 `DataSourceTransactionManager` 与事务代理的小型 Spring 测试上下文验证，不能把「直接 new 后回滚」当作有效证据。
- `InMemoryDraftRepository` 同步实现 `trySave`：`storyId + version` 或 id 已存在时不覆盖并返回 `false`。
- 旧版本行与段落不更新、不删除；新版本读取仍走现有 `findById` / `listByStory`。
- 接口层把领域校验消息转成 `EB-40001`；禁止修改 `DraftParagraph` 中面向生成的校验语义到「自动截断」或「跳过非法段落」，人工修订必须整笔拒绝。

### D4. 预览装配与 PDF 排版

`PreviewStory` 改为 `PreviewStory(String title, List<String> paragraphs, int photoCount)`（或等价的列表字段名；构造器校验非空且段落非空元素），`PreviewBook` / `PreviewChapter` 不变。`PreviewService` 新增依赖 `FinalSelectionService`，`render` 在目录校验后先遍历 `stories.findByBookId(bookId)` 的全部讲述调用 `resolveForPreview(story)`，用返回值构造 `PreviewStory` 放进 `previewById`，再按目录取用；这样列表页/告警按全书统计与预览失败口径一致，暂未入目录的讲述出现坏引用也会阻止渲染。目录、封面、页码计算与渲染器协议不动。`PreviewService.render` 的既有校验顺序保持：成员/书（404）→ 目录（`EB-40402`）→ 全书确认解析（可能 `EB-40903`，目录外讲述同样校验）→ 渲染（字体缺失 `EB-50302`）；最终稿不可用时不产出 PDF。

`PdfBoxPreviewRenderer` 只调整正文写入，不改封面/目录：

- `writeParagraph` 将 `text` 按 `\r\n|\r|\n` 拆成逻辑行（保留空行）；每行再按现有 `wrap` 折行并输出；每个逻辑行占据正常行距，空行也占一行，实现段内换行保留。
- 一个段落所有逻辑行输出完后，在下一段前追加固定段间距（如 `PARAGRAPH_GAP = 8f`，与 `BODY_LEADING = 17f` 可区分）；只在页还有内容时添加间距，跨页时避免页首空距。若一段最后一行恰好触发换页，间距不画在上一页页底也不画在新页页首，下一段直接从新页顶端开始。
- 段间距常量与正文行距分开定义，便于测试与后续版式调整；「标题/章节标题」仍沿用现有处理逻辑。

**测试策略**：`PdfBoxPreviewRendererTest` 用 `PDFTextStripper` 子类捕获 `TextPosition`，断言段内换行后下一行仍保留（文本与坐标）、跨段落第一行与上一段末行的纵向间距大于同一段内相邻行间距、且多段不合并成单行；`PreviewServiceTest` 用捕获型 renderer 断言传入的段落列表来自确认草稿版本而非原话，坏引用抛 `EB-40903`，未确认/原话/确认草稿三种路径与只读性（不改确认记录）。

### D5. HTTP 契约与错误码

均为现有 `/api/v1` 下的 JSON 信封 `ApiResponse<T>`，鉴权沿用 `CurrentUserResolver`：

| 方法 | 路径 | 请求体 | 响应 |
|---|---|---|---|
| POST | `/api/v1/books/{bookId}/drafts/{draftId}:revise` | `{ "baseVersion": 1, "title": "…", "paragraphs": [{ "text": "…", "sourceQuote": "…" }] }` | `ApiResponse<DraftView>`（新版本） |
| PUT | `/api/v1/books/{bookId}/stories/{storyId}/final` | `{ "source": "DRAFT", "draftId": "…" }` 或 `{ "source": "ORIGINAL" }` | `ApiResponse<FinalStatusView>` |
| GET | `/api/v1/books/{bookId}/finals` | — | `ApiResponse<List<FinalStatusView>>`（按讲述列表顺序，每篇一条） |

`FinalStatusView`：`storyId, confirmed, source, draftId, draftVersion, revision, confirmedBy, confirmedAt`（字段为 null 时 Jackson 输出 null；不新增序列化配置）。`Views.DraftView.of` 保持既有字段与部分；`final` 确认接口对非法 source/draftId 缺失返回 400 `EB-40001`，不因非法路径草率落到业务冲突。

`DraftController` 增加 revise；新增 `FinalController` 承载 PUT/GET；`ErrorCode` 增加：

- `DRAFT_VERSION_CONFLICT("EB-40902", 409, "成稿已有更新版本，请重新载入")`
- `FINAL_DRAFT_UNAVAILABLE("EB-40903", 409, "已确认的成稿暂不可用，请重新确认")`

现有 `GlobalExceptionHandler` 已把 `BusinessException` 按 code.status 映射，沿用即可。`ApplicationConfig` 装配：`StoryConfirmationRepository` 的 JDBC bean、`FinalSelectionService`、带 `finals` 的新 `PreviewService`；`DraftService` 构造不变。所有手工 new 的测试/配置调用点同步。

跨源口径：确认接口使用 `PUT`，浏览器经 Vite 代理发送非简单请求时仍带 `Origin`，会被 Spring CORS 校验拦截。`WebConfig` 的 `allowedMethods` 同步加入 `PUT`（保留既有 `GET/POST/OPTIONS`），`CorsConfigTest` 增加受信任来源的 `PUT` 预检用例。

### D6. 前端交互与状态归属

**API/types**：`app/src/api/types.ts` 加 `FinalSource = 'ORIGINAL' | 'DRAFT'`、`FinalStatus`、`ParagraphRevision`、`ReviseDraftPayload`；`client.ts` 加 `reviseDraft(bookId, draftId, payload)`、`confirmFinal(bookId, storyId, payload)`、`listFinals(bookId)`，复用统一错误解析与 `ApiError`。`request<T>` 已支持 PUT/POST JSON。

**成稿页 `DraftView.vue`**（保留既有 `generate-draft`、`draft-version`、`draft-paragraph`、`draft-quote` testid）：

- 状态：`stories`、`storyId`、`versions`、`draft`、`finals`、`editing`、`editTitle`、`editParagraphs`、`ackPending`、保存/确认 loading。
- 加载/切换讲述：`listStories(bookId)` → `listFinals(bookId)` 并存 `finalsByStory`；选中的 story 变化时重新拉版本，默认选最新版本，原话确认/未确认状态始终可操作，不依赖 `draft != null`。
- 三个标签页（Element Plus `el-tabs`，role=tab 名称固定）：**「候选草稿」**（编辑/版本）、**「已确认入书」**（`confirmed && source==='DRAFT'` 显示所选草稿版本与确认信息，缺失草稿时按现状显示「已确认成稿不可用，请重新确认」并可重新选择/确认原话）、**「已确认使用原话」**（展示讲述原文摘要或完整原文与确认信息；未确认时显示「尚未确认」提示）。
- 候选草稿编辑：点 `edit-draft` 进入编辑态，`draft-edit-title` + 每段 `draft-edit-text`、`draft-edit-quote`、`draft-edit-remove`，`draft-edit-add` 追加空白段；保存 `save-draft-revision` 以当前 `draft.version` 为 `baseVersion` 调 `reviseDraft`。成功后替换当前草稿并刷新版本列表（新版本高亮，旧版本仍可点选查看，查看旧版不自动编辑/确认）。409 时显示 `ApiError.message` 并给 `reload-draft` 按钮重新加载最新版本（清空编辑态和 ack）；400 显示原因保留编辑内容。
- 待确认核对：当前所选草稿 `pendingCount > 0` 时，确认按钮禁用直至勾选 `ack-pending-confirmations`（「已对照原话核对这一版」）；确认草稿按钮 `confirm-draft` 调 `confirmFinal(bookId, storyId, {source:'DRAFT', draftId: currentDraft.id})`。原话按钮 `confirm-original` 调 `{source:'ORIGINAL'}`（切到该 tab 后也可点）。确认/切换后刷新 `finals`；切换回已确认入书的同一草稿（`draft.id === final.draftId`）显示「当前已确认入书」，可重复确认但不重复产生记录。保存出 vN+1 后若确认仍是 vN，显示明显提示 `draft-not-selected-hint`「新版本尚未入书；预览仍使用已确认版本，确认这一版后才会替换」。
- 选择版本查看旧版时，编辑按钮可禁用或进入后保存必然 409；推荐禁止对非最新版本编辑并提示，减少无效冲突。但保存冲突（另一个窗口先保存）必须有 409 提示与重新载入入口。
- 页面文案保持非商业、克制，不引入「订阅/高级版」等。

**预览页 `PreviewView.vue`**：

- 继续用路由 `bookId`；`onMounted` 调 `loadFinals()`（`listFinals(bookId)`）；`render()` 生成成功后刷新 finals 并保留页码/PDF 展示。
- 来源汇总条（`data-testid="final-source-summary"`）按全书讲述状态显示计数：`confirmed && source==='DRAFT'` →「已确认成稿 N 篇」；`confirmed && source==='ORIGINAL'` →「使用讲述原话 M 篇」；`!confirmed && (source == null || source === 'ORIGINAL')` →「尚未确认，暂按原话 K 篇」；坏草稿引用（`!confirmed && source==='DRAFT'`）单独提示「有确认成稿不可用，重新生成会失败，请回成稿页重新确认」。渲染返回 `EB-40903` 时直接展示后端 message，不保留旧 PDF 误导用户（清空或明确标记旧预览不可用；推荐清空 `blobUrl/pages` 后展示错误）。
- 生成按钮 `render-preview` 与下载 `download-pdf`/`preview-pages` 保留；页面不再宣称「精装预览」，改为中性的「校对预览」/`170 × 240mm` 说明；空态提示「每次生成都会按当前最终稿选择重排；修改后请重新生成」。

**可测试的纯逻辑**：把状态到标签/计数的映射抽到 `app/src/lib/finalSelection.ts`（纯 TS，不依赖 DOM），如 `finalSourceSummary(finals)`、`isDraftSelected(final, draftId)`、`needsPendingAcknowledgement(draft)`、`toRevisePayload(...)`；用 Vitest 直接测试（现有 `vitest` 不引入 jsdom）。

### D7. 测试与验收布局

- **领域/应用单测**：`DraftParagraphTest`（标记折叠/长度/原样返回）；`DraftServiceTest` 扩展修订：成功 v2/manual/序号/原子、只改标记/删段/重排的继承、新增改写追加标记、出处不在原文/空字段/超长整笔 400、错 baseVersion 409、非成员与错配 404、并发 `trySave=false` 409；新增 `FinalSelectionServiceTest`（确认/幂等/切换/并发追加重试/list 坏引用/unavailable、预览解析三种状态、只读）；`InMemoryDraftRepository`、`InMemoryStoryConfirmationRepository`。
- **基础设施**：`JdbcDraftRepositoryTest` 增加 `trySave` 冲突与经 Spring 事务代理的段落失败回滚、V7 迁移与 `JdbcStoryConfirmationRepository` 唯一约束/最新查询/按书查询；`PdfBoxPreviewRendererTest` 段落/换行/间距；`PreviewServiceTest` 新装配与 EB-40903。
- **接口 E2E**：`DraftControllerTest`/新增 `FinalControllerTest` 覆盖 HTTP 状态、错误码、幂等；`PreviewE2ETest` 扩展为：建书讲述→生成草稿→修订 v2→确认 v2→PDFBox 提取 PDF 文本含修订后标题/正文且不含旧版特有内容；切原话后重新生成不含草稿特有标记；坏 draft 引用返回 409 `EB-40903` 非 PDF。
- **前端**：`app/src/lib/finalSelection.test.ts`（Vitest）；扩展 `app/e2e/desktop/full-chain.spec.ts` 或新增同项目端到端用例：生成草稿→编辑保存新版→勾核对→确认草稿→预览显示「已确认成稿 1 篇」并重新生成/下载→回到成稿页切到「已确认使用原话」→预览显示「使用讲述原话 1 篇」且重新生成成功。移动端用例至少保证页面加载不发生控制台异常/路由可达。
- **门禁**：`cd server && ./mvnw -B verify`、`cd app && pnpm -r lint && pnpm -r test && pnpm -r build`（若仓库实际无 `-r` 脚本则按根脚本 `pnpm test && pnpm build` 执行并记录）、`pnpm e2e`、`python scripts/check_links.py`、`openspec validate connect-drafts-to-preview --strict`。不要新增依赖。

## Risks / Trade-offs

- **并发确认循环**：依赖唯一约束 + 重试，极端高竞争下多读几次，但正确性由数据库保证且无锁表；测试用可注入的「前若干次 appendIfAbsent 返回 false」仓储验证重读推进。
- **标记判定依赖精确 `(text, sourceQuote)` 匹配**：改一个标点即视为改写并要求核对，这是保守但安全的；用户看到的待确认标记由服务端再次规范化，不会因删标记绕过。
- **既有生成测试可能断言旧构造函数**：`PreviewStory` 签名变化会波及全部 new 调用点，计划要求全仓 grep 同步修改，禁止保留把段落拼成单字符串的重载来掩盖问题。
- **PDF 文本提取不等同版式像素**：测试通过文本坐标间距断言段落/换行可辨识，留白具体数值属实现范围；不引入截图视觉基线以免跨平台字体差异导致假失败。
- **前端无组件单测库**：不新增依赖，页面交互由 Playwright 端到端覆盖；纯状态映射用 Vitest，组件内模板尽量薄。

## Migration Plan

1. 先落 V7 迁移与仓储接口/内存实现，保持旧接口兼容；现有数据无需回填，历史草稿默认为「未确认」。
2. 上线后预览行为对未确认用户保持不变（仍按原话），确认过草稿的用户预览切换为确认版本；如需回到原话在成稿页选「已确认使用原话」。
3. 回滚只需回退应用版本；V7 新表为纯增量，不影响旧版运行。

## Open Questions

无；实现期若遇到规格未覆盖的边界（例如来源字段与 UI 文案细节），以本设计与 specs 为准，偏离需写 `Ruling:` 记录。
