# connect-drafts-to-preview 执行计划

> **Goal**：让成稿可以人工修订成不可变新版本，并以只追加的最终稿选择明确「哪一版（或讲述原话）最终入书」；PDF 预览按生效选择装配并按段排版，界面如实展示来源与状态。
>
> **Architecture**：在 `draft` 领域增加 `FinalSource / StoryConfirmation / FinalStatus / StoryConfirmationRepository`，由 `FinalSelectionService` 承载确认、幂等、并发重试、状态查询与预览解析；`DraftService.revise` 复用 `Draft`/`DraftParagraph` 生成不可变新版本；`PreviewService` 不再直读 `story.content`，而是消费 `FinalSelectionService.resolveForPreview`，`PdfBoxPreviewRenderer` 按段落列表排版。JDBC 仓储继续用 `JdbcClient`，新增 V7 迁移；HTTP 层新增修订/确认/状态接口；Vue 3 成稿页增加编辑与三标签确认流，预览页展示来源统计。
>
> **Tech Stack**：Java 17、Spring Boot 4.2.x、JdbcClient、Flyway、H2/PostgreSQL、PDFBox；Vue 3 + Element Plus + Vite + TypeScript；Vitest、Playwright。不新增任何依赖。
>
> **Spec**：[proposal](../../../openspec/changes/connect-drafts-to-preview/proposal.md)、[draft delta](../../../openspec/changes/connect-drafts-to-preview/specs/draft/spec.md)、[book-render delta](../../../openspec/changes/connect-drafts-to-preview/specs/book-render/spec.md)、[design](../../../openspec/changes/connect-drafts-to-preview/design.md)、[tasks](../../../openspec/changes/connect-drafts-to-preview/tasks.md)。规格与本文冲突以 specs 为准；实现取舍以 design 的 D1–D7 为准。
>
> **Global Constraints**：只在 worktree `D:\ws-yl\echobook\.worktrees\connect-drafts-to-preview` 的当前分支 `change/connect-drafts-to-preview` 开发；禁止直接改 `openspec/specs/**`；每个任务严格 RED → GREEN → 提交，提交信息含任务编号；不引入依赖、不做商业功能、不把音频/ASR 带入 P1、不编造事实；AI/草稿文本出处必须逐字可回溯；旧版本与确认记录不可改删；不使用 `force` 类旁路。
>
> **Review Focus**：`DraftService.revise` 的继承/整笔拒绝/标记规范化；`FinalSelectionService` 的幂等与唯一键并发重试；`PreviewService` 不回退原话且只读；PDF 段落边界、段间距与段内换行；成稿页新版本不自动入书、待确认勾选、409 重载；预览来源计数与重新生成一致。

## 约定与命令

- 后端单模块测试可用 `cd server; ./mvnw -B -pl <module> -am -Dtest=<TestClass> -Dsurefire.failIfNoSpecifiedTests=false test`；若 PowerShell 不支持 `./mvnw`，用 `.\mvnw.cmd` 等价执行，报告中保留实际命令与结果。
- 模块名：`eb-domain`、`eb-application`、`eb-infrastructure`、`eb-presentation`、`eb-bootstrap`。每次提交前至少运行所改模块测试；组末再跑更宽范围。
- 前端：`cd app; pnpm test -- <file>` 或 `pnpm test`；类型/构建 `pnpm build`；E2E `pnpm e2e`（实际脚本以 `app/package.json` 为准）。
- 所有 Java 新文件保留与现有文件一致的 AGPL-3.0-or-later SPDX 头；TS/Vue 保留项目现有 Apache-2.0 头风格（如已采用），不手工改变许可证配置。
- 每个任务最后一步提交：`<type>(<scope>): <编号> <一句话>`；scope 优先用 capability（`draft` / `book-render`）或 `connect-drafts-to-preview`，type 按改动用 `feat/test/docs`。不 push、不合并、不归档。
- 若实现发现设计错误，在对应 `tasks.md` 条目的提交说明/交付记录写 `Ruling: <决定> — <理由> — <错了的代价>`，先修规格/设计再继续。

## 1. 最终稿选择的领域与持久化基础

### 1.1 领域类型与仓储端口

**Files**

- 新增 `server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/FinalSource.java`
- 新增 `server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/StoryConfirmation.java`
- 新增 `server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/FinalStatus.java`
- 新增 `server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/StoryConfirmationRepository.java`
- 新增 `server/eb-domain/src/test/java/io/r0ad/echobook/domain/draft/StoryConfirmationTest.java`

**Interfaces**

```java
public enum FinalSource { ORIGINAL, DRAFT }
public record StoryConfirmation(String id, String bookId, String storyId, int revision,
    FinalSource source, String draftId, String confirmedBy, Instant confirmedAt) {}
public record FinalStatus(String storyId, boolean confirmed, FinalSource source,
    String draftId, Integer draftVersion, int revision, String confirmedBy, Instant confirmedAt) {}
public interface StoryConfirmationRepository {
  Optional<StoryConfirmation> findLatestByStory(String storyId);
  List<StoryConfirmation> findLatestByBookId(String bookId);
  boolean appendIfAbsent(StoryConfirmation confirmation);
}
```

**Steps**

1. RED：写 `StoryConfirmationTest`：合法 DRAFT/ORIGINAL 可构造；`revision < 1`、null source、DRAFT 的 draftId 为 null/空白、ORIGINAL 携带非空 draftId 均抛 `IllegalArgumentException`；`FinalStatus` 未确认形态可构造（`source/draftId/draftVersion/confirmedBy/confirmedAt` 可为 null、`revision=0`）。
2. 运行 `cd server; ./mvnw -B -pl eb-domain -am -Dtest=StoryConfirmationTest -Dsurefire.failIfNoSpecifiedTests=false test`，看到编译失败（类型不存在）。
3. GREEN：按 design D1 添加四个类型；紧凑构造器校验必填字段（id/bookId/storyId/confirmedBy/confirmedAt 非空、非空白）与来源约束，错误消息用中文可读文本。
4. 复跑上述命令，断言测试全绿；`git commit -m "feat(draft): 1.1 增加最终稿确认领域模型"`。

### 1.2 待确认标记规范化

**Files**

- 修改 `server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/DraftParagraph.java`
- 新增 `server/eb-domain/src/test/java/io/r0ad/echobook/domain/draft/DraftParagraphTest.java`

**Interfaces**

```java
public static String normalizeForConfirmation(String text, boolean needsConfirmation);
```

`of(...)` 改用该方法；`needsConfirmation == true` 时，`text.strip()` 后循环剥离尾部空白与末尾 `[待确认]` 再追加恰好一个标记；`false` 时仅 `strip()` 原样返回（即使文本原本以标记结尾也不改动）。

**Steps**

1. RED：`DraftParagraphTest` 覆盖：无标记待确认→追加一个；已带一个→不变；已带两个 `[待确认][待确认]` 或 `结尾 [待确认] [待确认]`→折叠为一个；无标记且无需核对→不追加；`of` 与直接规范化结果一致；构造器仍拒绝待确认但未以标记结尾/正文为空/超长。
2. 运行 `cd server; ./mvnw -B -pl eb-domain -am -Dtest=DraftParagraphTest -Dsurefire.failIfNoSpecifiedTests=false test`，确认因方法不存在/重复标记用例失败。
3. GREEN：实现 `normalizeForConfirmation` 并让 `of` 调用；不改变 `DraftParagraph` 现有字段、构造器长度限制与 `MAX_*` 常量。
4. 复跑 `DraftParagraphTest` 与既有 `DraftTest`（`-Dtest=DraftParagraphTest,DraftTest`）全绿；`git commit -m "feat(draft): 1.2 规范化待确认标记"`。

### 1.3 确认记录表与 JDBC 仓储

**Files**

- 新增 `server/eb-infrastructure/src/main/resources/db/migration/V7__story_confirmation.sql`
- 新增 `server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/persistence/JdbcStoryConfirmationRepository.java`
- 新增 `server/eb-infrastructure/src/test/java/io/r0ad/echobook/infrastructure/persistence/JdbcStoryConfirmationRepositoryTest.java`

**Interfaces**

```java
@Repository
public class JdbcStoryConfirmationRepository implements StoryConfirmationRepository {
  public JdbcStoryConfirmationRepository(JdbcClient jdbc);
}
```

**Steps**

1. RED：测试（参照 `JdbcDraftRepositoryTest` 的 H2 + Flyway 初始化方式）断言：V7 后表存在；append 两条同 story 不同 revision 成功；相同 `(story_id, revision)` 第二次 `appendIfAbsent` 返回 `false` 且首条不变；`findLatestByStory` 取最大 revision；`findLatestByBookId` 每篇只返回最大 revision 且按 story_id 排序；同 story 的不同 revision 可并存；检查约束拒绝 `DRAFT` 无 draftId 与 `ORIGINAL` 带 draftId。运行 `cd server; ./mvnw -B -pl eb-infrastructure -am -Dtest=JdbcStoryConfirmationRepositoryTest -Dsurefire.failIfNoSpecifiedTests=false test` 看到 RED。
2. GREEN：按 design D1 写 V7 DDL（列名按 design 的 snake_case，时间用 `TIMESTAMP`，H2/Postgres 兼容）与 `JdbcStoryConfirmationRepository`（`JdbcClient`；查询映射 `FinalSource.valueOf`；`appendIfAbsent` 仅捕获唯一键冲突 `DuplicateKeyException` 返回 false，其余异常重抛）。
3. 复跑测试全绿；并跑 `JdbcDraftRepositoryTest` 确认迁移无破坏；`git commit -m "feat(draft): 1.3 持久化最终稿确认记录"`。

### 1.4 草稿原子保存（事务与版本冲突）

**Files**

- 修改 `server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/DraftRepository.java`
- 修改 `server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/persistence/JdbcDraftRepository.java`
- 修改 `server/eb-application/src/test/java/io/r0ad/echobook/application/draft/InMemoryDraftRepository.java`
- 修改 `server/eb-infrastructure/src/test/java/io/r0ad/echobook/infrastructure/persistence/JdbcDraftRepositoryTest.java`
- 更新（仅在构造/实现受影响时）其他手写 `DraftRepository` 测试替身，用 `grep -R "implements DraftRepository" server` 找全

**Interfaces**

```java
// DraftRepository 新增
boolean trySave(Draft draft, List<DraftParagraph> paragraphs);
```

`trySave`：`(storyId, version)`（或 id）已存在时不覆盖、返回 false；成功时草稿行 + 全部段落行在同一事务提交。`save` 原行为保持。

**Steps**

1. RED：在 `JdbcDraftRepositoryTest` 增加：`trySave` 新版本返回 true 且可按 id 查回段落；同 story/version 第二次 `trySave` 返回 false、旧内容不变；用带 `@EnableTransactionManagement`、`DataSourceTransactionManager`、`JdbcClient` 与 `JdbcDraftRepository` 的小型 Spring 测试上下文（测试内部 `@Configuration`）调用 `trySave`，传入含违反约束/超长段落或故意触发 DB 错误的段落列表，断言抛出异常后 `eb_draft` 与 `eb_draft_paragraph` 均无此版本残留。同步给 `InMemoryDraftRepository` 写最小 `trySave` 使编译通过但先不实现事务问题；运行 `cd server; ./mvnw -B -pl eb-infrastructure -am -Dtest=JdbcDraftRepositoryTest -Dsurefire.failIfNoSpecifiedTests=false test` 看到失败。注意：直接 `new JdbcDraftRepository(jdbc)` 无事务代理，不能用于证明回滚。
2. GREEN：`JdbcDraftRepository` 继续用 `JdbcClient`；提取私有 `insertDraft`/`insertParagraphs`。`trySave` 标 `@Transactional`：插入草稿行，仅此处捕获 `DuplicateKeyException` 返回 false；再插入全部段落，异常向外抛由事务回滚。`save` 标 `@Transactional` 且行为不变。`InMemoryDraftRepository.trySave` 同步检查冲突后复用保存逻辑（不得部分写入）。
3. 复跑测试；再跑 `cd server; ./mvnw -B -pl eb-application -am -Dtest=DraftServiceTest -Dsurefire.failIfNoSpecifiedTests=false test` 确认既有生成路径不变；`git commit -m "feat(draft): 1.4 原子保存草稿版本"`。

## 2. 人工修订与最终稿服务

### 2.1 DraftService 人工修订

**Files**

- 修改 `server/eb-application/src/main/java/io/r0ad/echobook/application/draft/DraftService.java`
- 修改 `server/eb-application/src/test/java/io/r0ad/echobook/application/draft/DraftServiceTest.java`
- （如需更清晰）新增 `server/eb-application/src/main/java/io/r0ad/echobook/application/draft/ParagraphRevision.java`，否则作为 `DraftService` 内 public record

**Interfaces**

```java
public record ParagraphRevision(String text, String sourceQuote) {}
public DraftWithParagraphs revise(String userId, String bookId, String draftId, int baseVersion,
    String title, List<ParagraphRevision> paragraphs);
```

**Steps**

1. RED：在 `DraftServiceTest` 覆盖 design D3：①以最新 v1 为基准保存合法修订→返回 v2、`generatedBy="manual"`、标题与顺序一致、`orderNo` 从 1 连续、每段新 id、出处保留；按 id 再查 v1 与讲述原文完全未变。②删除/重排：保留段落的 `needsConfirmation` 与 `(text,sourceQuote)` 原样；重复旧段最多匹配一次（额外同键副本为新段→true）。③改写未核对段/新增段→true 且末尾恰好一个 `[待确认]`；提交正文已带标记或重复标记→折叠为一个；未确认段仅改动出处→true；待确认段删标记但文本改变→true 并补回。④正文加上标记后 2001 字→400 `EB-40001` 且无新版本；空标题/81 字标题/空段列表/null 元素/空正文/2001 字正文/空出处/1001 字出处/出处仅是改字后非子串/大小写不一致→全部 400 `EB-40001` 且版本数与内容不变；出处首尾带空白但 strip 后是原文子串→通过并保存 strip 值。⑤`baseVersion` 小于或大于当前最新→409 `EB-40902`、不新增版本。⑥非成员、draftId 不存在、`bookId` 与草稿书不符→404 `EB-40401`（鉴权先于版本冲突：非成员用错 baseVersion 仍 404）。⑦仓储 `trySave` 返回 false（可用测试子类/包装 `DraftRepository`）→409 `EB-40902`。运行 `cd server; ./mvnw -B -pl eb-application -am -Dtest=DraftServiceTest -Dsurefire.failIfNoSpecifiedTests=false test` 看 RED。
2. GREEN：按 design D3 实现 `revise` 与纯判定逻辑（建议私有静态方法：`normalizeTitle`、`validateParagraphs`、`inheritConfirmationFlags` 用 `Map<Key, Integer>` 或 `ArrayDeque` 多重集）；只调用 `DraftParagraph.normalizeForConfirmation` 判长/构造，不重写其规则；校验顺序严格按 design；所有错误消息中文可读锚定相应字段（例如「第 2 段出处未在讲述原文中逐字找到」）。不改 `generate` 的行为。
3. 复跑 `DraftServiceTest`（含既有生成用例）与 `DraftParagraphTest` 全绿；`git commit -m "feat(draft): 2.1 支持成稿人工修订"`。

### 2.2 FinalSelectionService 与内存仓储

**Files**

- 新增 `server/eb-application/src/main/java/io/r0ad/echobook/application/draft/FinalSelectionService.java`
- 新增 `server/eb-application/src/main/java/io/r0ad/echobook/application/draft/ResolvedFinal.java`
- 新增 `server/eb-application/src/test/java/io/r0ad/echobook/application/draft/InMemoryStoryConfirmationRepository.java`
- 新增 `server/eb-application/src/test/java/io/r0ad/echobook/application/draft/FinalSelectionServiceTest.java`

**Interfaces**

```java
public class FinalSelectionService {
  public FinalSelectionService(BookRepository books, StoryRepository stories, DraftRepository drafts,
      StoryConfirmationRepository confirmations, Clock clock);
  public List<FinalStatus> list(String userId, String bookId);
  public FinalStatus confirm(String userId, String bookId, String storyId, FinalSource source, String draftId);
  public ResolvedFinal resolveForPreview(Story story);
}
public record ResolvedFinal(String title, List<String> paragraphs, boolean confirmed,
    FinalSource source, String draftId, Integer draftVersion, int revision) {}
```

**Steps**

1. RED：先写内存仓储（保持插入顺序、拒绝重复 `(storyId,revision)`、提供读取全部记录供只追加断言）和 `FinalSelectionServiceTest`：①未确认 list 返回 `confirmed=false, source=null, revision=0`，不追加记录；②确认 DRAFT v1→revision 1、source=DRAFT、draftId/version、确认人/注入 Clock 时间；重复相同确认返回同一状态、记录数不变；③DRAFT v1→ORIGINAL→DRAFT v1（同一旧版）形成 revision 1/2/3 三条记录且旧记录原样，生效依次 DRAFT/ORIGINAL/DRAFT；④确认 v1 后新建 v2 不改变生效（仍 v1），确认 v2 才 revision+1 指向 v2；ORIGINAL 不带 draftId；⑤并发：注入 `appendIfAbsent` 首次返回 false（模拟别人先写入）第二次成功的包装仓储，确认最终 revision = 观察到的最大 +1，且无覆盖（可用带记录列表的仓储断言）；⑥blanks：source/null、DRAFT 缺 draftId、ORIGINAL 带 draftId/nonblank→400 `EB-40001`；⑦非成员、未知 book/story、story 属另一书、draft 不存在/属另一讲述/另一书、draft 段落为空→404 `EB-40401` 且无新记录；⑧list 校验成员并覆盖坏引用：记录 DRAFT 但草稿缺失/归属不符/无段落→status `confirmed=false, source=DRAFT, draftId=原值, draftVersion=null, revision>0` 且不抛异常；⑨resolveForPreview 三正常路径返回正确标题/段落、`UNCONFIRMED` 时 confirmed=false、ORIGINAL confirmed=true；坏引用抛 409 `EB-40903`；调用 resolve/list 不增记录、不改时间（只读断言）；⑩`ResolvedFinal` 防御性复制/段落不可变。运行 `cd server; ./mvnw -B -pl eb-application -am -Dtest=FinalSelectionServiceTest -Dsurefire.failIfNoSpecifiedTests=false test` 看 RED。
2. GREEN：按 design D2 实现。确认循环必须重新调用 `confirmations.findLatestByStory(storyId)`，每次重试用新的最新 revision；成功返回新增记录解析后的状态。`list` 用 `confirmations.findLatestByBookId` 建 map，保持 `stories.findByBookId(bookId)` 顺序；`FinalStatus` 的解析对 DRAFT 用 `drafts.findById` 并校验书/讲述/段落非空。`resolveForPreview` 的 DRAFT 校验同样完整，不可用抛 `ErrorCode.FINAL_DRAFT_UNAVAILABLE`。
3. 复跑测试全绿；`git commit -m "feat(draft): 2.2 增加最终稿选择服务"`。

### 2.3 错误码与 Spring 装配

**Files**

- 修改 `server/eb-common/src/main/java/io/r0ad/echobook/common/ErrorCode.java`（若实际在 `eb-domain` 或 `eb-application`，以现有 import 路径为准，用 grep 定位 `enum ErrorCode`）
- 修改 `server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/config/ApplicationConfig.java`

**Interfaces**

- `ErrorCode.DRAFT_VERSION_CONFLICT("EB-40902", 409, ...)`、`ErrorCode.FINAL_DRAFT_UNAVAILABLE("EB-40903", 409, ...)`；沿用现有枚举构造签名与 `GlobalExceptionHandler`。
- 新增 beans：`FinalSelectionService finalSelectionService(BookRepository,StoryRepository,DraftRepository,StoryConfirmationRepository,Clock)`；`PreviewService previewService(..., FinalSelectionService finals, PreviewRenderer renderer)`（具体替换旧的四参 bean，见 4.2）；`JdbcStoryConfirmationRepository` 由 `@Repository` 扫描自动成为 `StoryConfirmationRepository`，确认 `ApplicationConfig` 没重复声明导致歧义。`DraftService` bean 构造参数不变。

**Steps**

1. RED：在已有 `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/PreviewE2ETest.java` 或新增 `FinalSelectionBeanTest` 写最小 Spring 上下文/启动断言：`FinalSelectionService` bean 可注入；`ErrorCode.valueOf("DRAFT_VERSION_CONFLICT").status()==409` 等。检查枚举实际方法名（getCode/getStatus 等）后再断言；运行 `cd server; ./mvnw -B -pl eb-bootstrap -am -Dtest=<该测试> -Dsurefire.failIfNoSpecifiedTests=false test` 看 RED（当前枚举缺常量/bean 缺依赖）。
2. GREEN：添加枚举常量并更新装配；`PreviewService` 构造暂按 4.2 目标签名一起改会牵涉测试——若此任务先只装配新 service、`previewService` 留到 4.2 修改，则新增测试只断言 FinalSelectionService bean 与 ErrorCode。不要为通过编译保留旧构造并隐藏迁移工作。
3. 复跑该测试与 `cd server; ./mvnw -B -pl eb-application -am -Dtest=FinalSelectionServiceTest -Dsurefire.failIfNoSpecifiedTests=false test` 全绿；`git commit -m "feat(draft): 2.3 登记最终稿错误码与服务装配"`。

## 3. 后端接口契约

### 3.1 修订接口

**Files**

- 修改 `server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/api/DraftController.java`
- 修改 `server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/api/Views.java`（仅当需要请求/映射辅助时；DraftView 既有字段保持）
- 修改 `server/eb-presentation/src/test/java/io/r0ad/echobook/presentation/api/DraftControllerTest.java`

**Interfaces**

```http
POST /api/v1/books/{bookId}/drafts/{draftId}:revise
Authorization: Bearer ...
Content-Type: application/json

{ "baseVersion": 1, "title": "成稿标题", "paragraphs": [ { "text": "正文", "sourceQuote": "原文子串" } ] }

→ 200 ApiResponse<Views.DraftView>（新版本，字段不变）
```

控制器定义 `record ReviseDraftRequest(Integer baseVersion, String title, List<ParagraphRequest> paragraphs)` / `ParagraphRequest(String text,String sourceQuote)`（可放控制器内或 Views）；`baseVersion` 缺失/null 按 400 `EB-40001` 处理（不 NPE）；段落列表 null 交由 service 校验为 400；调用 `drafts.revise(userId, bookId, draftId, baseVersion, title, mapped)`。

**Steps**

1. RED：`DraftControllerTest`（参照现有 MockMvc + 登录/建书/生成/注入 Clock 夹具）新增：成功 revise 返回 200、data.version=2、title/paragraphs/generatedBy="manual"；错误 baseVersion→409 且 code=`EB-40902`；非法段落/非法出处→400 code=`EB-40001`；非成员→404 `EB-40401`；未登录→401（沿用现状）；缺失/非数字 baseVersion→400。运行 `cd server; ./mvnw -B -pl eb-presentation -am -Dtest=DraftControllerTest -Dsurefire.failIfNoSpecifiedTests=false test` 看 RED。
2. GREEN：添加 `@PostMapping("/books/{bookId}/drafts/{draftId}:revise")` 与映射；保持既有 generate/get/versions 路径行为不变；异常由现有 `GlobalExceptionHandler` 输出统一信封。注意 `@RequestBody` 缺失/JSON 解析错误走既有 400 处理；`baseVersion` 用 `Integer` 并显式判空后抛 `BusinessException(ErrorCode.VALIDATION_FAILED, "基准版本不能为空")`。
3. 复跑 `DraftControllerTest` 全绿；`git commit -m "feat(draft): 3.1 提供成稿修订接口"`。

### 3.2 最终稿确认与查询接口

**Files**

- 新增 `server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/api/FinalController.java`
- 修改 `server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/api/Views.java`
- 新增 `server/eb-presentation/src/test/java/io/r0ad/echobook/presentation/api/FinalControllerTest.java`

**Interfaces**

```http
PUT  /api/v1/books/{bookId}/stories/{storyId}/final
{ "source": "DRAFT", "draftId": "<id>" } | { "source": "ORIGINAL" }
→ 200 ApiResponse<Views.FinalStatusView>

GET  /api/v1/books/{bookId}/finals
→ 200 ApiResponse<List<Views.FinalStatusView>>（按讲述顺序每篇一条）
```

`Views.FinalStatusView` 字段：`storyId, confirmed, source, draftId, draftVersion, revision, confirmedBy, confirmedAt`；`of(FinalStatus)` 静态映射。请求 `source` 用字符串接收并严格解析 `FinalSource.valueOf`（null/空/小写/未知均视为 400 `EB-40001`，不靠 Jackson 默认错误掩盖）；`ORIGINAL` 时空白 `draftId` 归一为 null，非空白→400；`DRAFT` 时空白/缺失→400。`FinalController` 注入 `FinalSelectionService` 与 `CurrentUserResolver`。

**Steps**

1. RED：`FinalControllerTest` 覆盖：建书两篇讲述，一篇未确认→GET finals 返回两条且顺序稳定、未确认条 `confirmed=false/source=null/revision=0` 等；PUT DRAFT→200 且 status 正确；重放同 PUT→200 且 revision 不变且记录数不变（通过再次 GET/服务层观察）；切 ORIGINAL→revision+1；选回旧 DRAFT→revision 继续递增；PUT 不存在/错属成稿→404 `EB-40401`；非成员 GET/PUT→404；未登录→401；source null/小写/未知、DRAFT 缺 draftId、ORIGINAL 带 draftId→400 `EB-40001`；GET 对坏引用（如直接构造记录指向缺失草稿）仍 200 `confirmed=false`。运行 `cd server; ./mvnw -B -pl eb-presentation -am -Dtest=FinalControllerTest -Dsurefire.failIfNoSpecifiedTests=false test` 看 RED。
2. GREEN：实现 `FinalController` 与 view 映射；错误码映射依赖 2.3。`GET finals` 调 `list(userId, bookId)`；`PUT final` 调 `confirm(userId, bookId, storyId, parsedSource, draftId)`。
3. 复跑 `FinalControllerTest` 全绿；`git commit -m "feat(draft): 3.2 提供最终稿确认与查询接口"`。

### 3.3 确认记录持久化端到端

**Files**

- 修改 `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/DraftE2ETest.java`
- 新增或修改 `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/FinalSelectionE2ETest.java`

**Interfaces**

- 使用真实 H2/Flyway/Spring 上下文与 HTTP 客户端（沿用 `DraftE2ETest`/`FullChainE2ETest` 的登录夹具），不 mock 仓储。

**Steps**

1. RED：写 E2E：注册登录→建书→讲述→生成草稿→revise 得 v2→PUT final DRAFT v2→GET finals 核对；重复 PUT 不增 revision；直接查询数据库（注入 `JdbcClient`）断言 `eb_story_confirmation` 行数与 revision 序列；切 ORIGINAL、再选回 v2→三条记录、旧行字段未改；另起用户/另一本书验证 404 且无记录；重启上下文或新请求读取仍生效（持久化非内存假象）。运行 `cd server; ./mvnw -B -pl eb-bootstrap -am -Dtest=FinalSelectionE2ETest -Dsurefire.failIfNoSpecifiedTests=false test` 看 RED。
2. GREEN：如测试暴露映射/事务/装配问题，修实现（不改规格）；若只需测试夹具就只加测试。
3. 复跑 `FinalSelectionE2ETest`、`DraftE2ETest` 全绿；`git commit -m "test(draft): 3.3 验证最终稿确认持久化链路"`。

## 4. 预览装配与 PDF 段落排版

### 4.1 PreviewStory 改为段落列表并调整渲染器

**Files**

- 修改 `server/eb-application/src/main/java/io/r0ad/echobook/application/render/PreviewStory.java`
- 修改 `server/eb-application/src/main/java/io/r0ad/echobook/application/render/PdfBoxPreviewRenderer.java`（若实际在 infrastructure/render 则用 grep 定位并修改该实际路径）
- 修改 `server/eb-application/src/test/java/io/r0ad/echobook/application/render/PdfBoxPreviewRendererTest.java`
- 更新所有 `new PreviewStory(` 调用点（`grep -R "new PreviewStory" server`，预期包含 PreviewService 与测试；由 4.2 同步改 PreviewService）

**Interfaces**

```java
public record PreviewStory(String title, List<String> paragraphs, int photoCount) {
  // 紧凑构造器：title 非空、paragraphs 非 null/非空、每个段落非 null 且非空白；防御性 List.copyOf
}
```

**Steps**

1. RED：将 `PdfBoxPreviewRendererTest` 中构造输入改为段落列表并新增：①单段文本含 `\n`：提取的 `TextPosition` 显示换行后的内容另起下一行、缩进/位置正确，不被空格压成一行；②三个非空段（后两段很短）：按顺序提取，三段首行 y 不同且段间纵向间距明显大于同段内相邻折行间距（用 `PDFTextStripper` 子类捕获 `writeString(String, List<TextPosition>)` 或 `TextPosition` 坐标，容差用小浮点阈值，不写死精确像素）；③长段折成多行后下一段仍在正确基线，段间距与正文 leading 分离；④空行保留一个行距；⑤连续多段跨页时新页页首不出现多余空白且文本不丢；⑥`PreviewStory` 无效输入抛 `IllegalArgumentException`（空段落列表/含 blank）。先编译失败（构造签名不匹配）算 RED 一部分，确保看到新增测试失败点。运行 `cd server; ./mvnw -B -pl eb-application -am -Dtest=PdfBoxPreviewRendererTest -Dsurefire.failIfNoSpecifiedTests=false test`。
2. GREEN：`PreviewStory` 改 record；按 design D4 重写渲染器正文写入：`writeParagraph` 按 `\r\n|\r|\n` 拆逻辑行（`split(regex, -1)` 保留空行），每逻辑行按现有 wrap 折行；段末追加固定 `PARAGRAPH_GAP`（与 `BODY_LEADING` 区分，常量 `private static final float`）；跨页时不让间距落在页底/新页页首；封面/目录写入兼容新类型（目录若用标题直接用 title）。若渲染器源在 `eb-infrastructure`，测试在其模块，对应命令换 `-pl eb-infrastructure`；设计以实际包为准。
3. 复跑 `PdfBoxPreviewRendererTest` 全绿；`git commit -m "feat(book-render): 4.1 按段落排版预览正文"`。

### 4.2 PreviewService 按最终稿选择装配

**Files**

- 修改 `server/eb-application/src/main/java/io/r0ad/echobook/application/render/PreviewService.java`
- 修改 `server/eb-application/src/test/java/io/r0ad/echobook/application/render/PreviewServiceTest.java`
- 修改 `server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/config/ApplicationConfig.java` 的 `previewService` bean（若 2.3 未改完）

**Interfaces**

```java
public PreviewService(BookRepository books, StoryRepository stories, OutlineRepository outlines,
    FinalSelectionService finals, PreviewRenderer renderer);
```

`toPreviewChapter` 不再直接用 `story.content()` 构造 `PreviewStory`；对每篇故事调用 `finals.resolveForPreview(story)`，将 `title`、`paragraphs` 传给 `PreviewStory`。`storyTitle` 方法可保留为 `static package-private` 供 `FinalSelectionService` 复用或迁到共享工具；避免两套标题算法。

**Steps**

1. RED：改造 `PreviewServiceTest` 构造（fixture 仓储 + `FinalSelectionService` + 捕获式 renderer）：①未确认：传给 renderer 的篇目仍是 `storyTitle(original)` 与 `List.of(story.content())`；②确认 ORIGINAL（即使草稿存在）：仍原话；③确认 DRAFT v2：标题来自 `draft.title()`，paragraphs 为该版全部段落文本、顺序正确，不含旧版本特有内容、不把 `story.content()` 当正文；④无目录时仍 `EB-40402` 且在解析 final 前失败（不抛 EB-40903）；⑤非成员/未知书仍 `EB-40401`；⑥记录坏 DRAFT（draft 缺失/属其他 story/无段落）→抛 409 `EB-40903`，renderer 未被调用、返回体无 PDF；⑦调用 render 前后确认记录数/revision/时间不变（只读）。运行 `cd server; ./mvnw -B -pl eb-application -am -Dtest=PreviewServiceTest -Dsurefire.failIfNoSpecifiedTests=false test` 看 RED。
2. GREEN：修改 `PreviewService` 构造函数/字段/装配循环；顺序保持成员→书→outline→final 解析→renderer；异常透传 `BusinessException`。更新 `ApplicationConfig.previewService` 注入 `FinalSelectionService`。用 `grep -R "new PreviewService" server` 修正所有调用点/测试。
3. 复跑 `PreviewServiceTest` 与 `PdfBoxPreviewRendererTest` 全绿；`git commit -m "feat(book-render): 4.2 预览按最终稿选择装配正文"`。

### 4.3 预览全链与 PDF 内容 E2E

**Files**

- 修改 `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/PreviewE2ETest.java`
- 视需要调整 `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/FullChainE2ETest.java`

**Interfaces**

- 使用 PDFBox `Loader.loadPDF(bytes)` + 自定义 `PDFTextStripper`（可在测试内私有类捕获坐标）断言正文；使用 HTTP 接口完成建书→讲述→记忆/目录（沿用现有夹具）→生成草稿→修订 v2→确认→预览。

**Steps**

1. RED：在 `PreviewE2ETest` 增补：①建书三篇讲述/三章均未确认→预览 200/application-pdf、页数 ≥5、提取文本有书名/章节名/原文；②生成并修订 v2（标题与正文含唯一标记 A、v1 含唯一标记 B、v2 三段含段内换行），确认 v2→预览文本含 A 和 v2 全部三段正文，不含 B；捕获坐标断言段间距与段内换行；③切 ORIGINAL→重新预览文本含原讲述、不含 A；④直接删除/改写数据库确认指向的草稿、或写入指向不存在草稿的确认记录（用 `JdbcClient` 测试夹具构造坏引用，连同原话与其他旧版本仍在的场景）→POST 预览返回 HTTP 409、JSON code `EB-40903`、Content-Type 不是 PDF、响应体不含原文/其他版本标记；⑤预览请求前后确认表行数与 revision 不变。运行 `cd server; ./mvnw -B -pl eb-bootstrap -am -Dtest=PreviewE2ETest -Dsurefire.failIfNoSpecifiedTests=false test` 看 RED。
2. GREEN：修复集成中暴露的问题（保持实现与 design 契约）；不要通过渲染占位文本或回退逻辑让坏引用「过测」。
3. 复跑 `PreviewE2ETest`、`FullChainE2ETest` 全绿；`git commit -m "test(book-render): 4.3 验证预览按确认成稿排版"`。

## 5. 前端成稿修订与确认流

### 5.1 API 客户端、类型与最终稿状态纯函数

**Files**

- 修改 `app/src/api/types.ts`
- 修改 `app/src/api/client.ts`
- 新增 `app/src/lib/finalSelection.ts`
- 新增 `app/src/lib/finalSelection.test.ts`

**Interfaces**

```ts
export type FinalSource = 'ORIGINAL' | 'DRAFT'
export interface FinalStatus {
  storyId: string; confirmed: boolean; source: FinalSource | null; draftId: string | null
  draftVersion: number | null; revision: number; confirmedBy: string | null; confirmedAt: string | null
}
export interface ParagraphRevision { text: string; sourceQuote: string }
export interface ReviseDraftPayload { baseVersion: number; title: string; paragraphs: ParagraphRevision[] }
// client.ts
reviseDraft(bookId: string, draftId: string, payload: ReviseDraftPayload): Promise<Draft>
confirmFinal(bookId: string, storyId: string, payload: { source: FinalSource; draftId?: string }): Promise<FinalStatus>
listFinals(bookId: string): Promise<FinalStatus[]>
```

编码路径时 `draftId`/`storyId` 使用 `encodeURIComponent`（若现有 client 未编码则此方法内编码；`POST .../drafts/${encodeURIComponent(draftId)}:revise`，`PUT .../stories/${encodeURIComponent(storyId)}/final`，`GET .../finals`）。

`app/src/lib/finalSelection.ts` 纯函数（供 DraftView/PreviewView 复用）：

```ts
export type FinalBucket = 'draft' | 'original' | 'unconfirmed' | 'unavailable'
export function classifyFinal(final: FinalStatus): FinalBucket
export function finalSourceSummary(finals: FinalStatus[]): Record<FinalBucket, number>
export function isDraftSelected(final: FinalStatus | undefined, draftId: string | undefined): boolean
export function needsPendingAcknowledgement(draft: Draft | null): boolean
export function buildRevisePayload(draft: Draft, title: string, paragraphs: ParagraphRevision[]): ReviseDraftPayload
```

分类：`confirmed && source==='DRAFT'`→draft；`confirmed && source==='ORIGINAL'`→original；`!confirmed && source===null`→unconfirmed；`!confirmed && source==='ORIGINAL'`→unconfirmed（暂按原话，`classify` 归 unconfirmed）；`!confirmed && source==='DRAFT'`→unavailable（防止坏引用误算成暂按原话）。`isDraftSelected` 必须 `confirmed && source==='DRAFT' && draftId===draft.id`。

**Steps**

1. RED：`finalSelection.test.ts` 用 Vitest 覆盖四类状态/全未确认/混合 1+1+1/source ORIGINAL 但 confirmed=false 归 unconfirmed/坏草稿 unavailable 不计入暂按原话；`isDraftSelected` 版本不同（同 story 但 draftId 旧版）为 false；`needsPendingAcknowledgement(null)` false、0 段 false、任一 `needsConfirmation` true；`buildRevisePayload` 使用 `draft.version` 且不修改原数组。运行 `cd app; pnpm test -- src/lib/finalSelection.test.ts` 看 RED（模块不存在）。
2. GREEN：补 `types.ts`/`client.ts` 方法与 `finalSelection.ts` 实现，复用现有 request/error 解析；不改变既有方法行为。
3. 复跑上述 Vitest 与 `pnpm build` 类型检查全绿；`git commit -m "feat(draft): 5.1 补充最终稿前端接口与状态函数"`。

### 5.2 成稿页：编辑、保存新版本、三标签与确认

**Files**

- 修改 `app/src/views/DraftView.vue`
- 视需要新增子组件 `app/src/components/DraftEditor.vue`、`app/src/components/FinalStatusPanel.vue`（可选；若逻辑仍全在 DraftView 亦可，但保持模板薄）
- 修改 `app/src/styles.css` 或现有视图样式入口（仅新增所需样式，沿用设计系统变量/类）

**Interfaces**

- 使用 5.1 的 `api.reviseDraft/confirmFinal/listFinals` 与纯函数；
- 稳定 testid 契约（E2E 依赖，必须全部落实到 DOM）：既有 `generate-draft`、`draft-version`、`draft-paragraph`、`draft-quote`；新增 `draft-tabs`、`tab-candidates`、`tab-confirmed-draft`、`tab-confirmed-original`、`edit-draft`、`draft-edit-title`、`draft-edit-text`（每段 textarea）、`draft-edit-quote`（每段输入）、`draft-edit-remove`、`draft-edit-add`、`save-draft-revision`、`cancel-draft-edit`、`reload-draft`、`ack-pending-confirmations`、`confirm-draft`、`confirm-original`、`draft-not-selected-hint`、`confirmation-error`、`current-final-badge`、`confirmed-draft-version`、`confirmed-original-panel`。

**UI 行为（对应 design D6）**

1. `onMounted`：`listStories(bookId)` + `listFinals(bookId)`；切讲述时加载版本并选最新、保留 finals；无草稿仍可点「确认使用讲述原话」。
2. 三个标签精确名称「候选草稿」「已确认入书」「已确认使用原话」。候选标签展示版本列表、当前正文/出处、当前是否生效；已确认入书展示 `final.confirmed && source==='DRAFT'` 的版本与确认信息（如确认人/时间，存在时）；坏引用 `classifyFinal==='unavailable'` 显示「已确认成稿不可用，请重新确认」并允许改选原话/其他草稿；已确认使用原话显示原文与「使用讲述原话」状态（未确认时提示尚未确认，不冒充已确认）。
3. 编辑按钮对非最新版本禁用并提示「历史上版本只读，请切到最新版再编辑」；点击 `edit-draft` 从当前草稿拷贝 title/paragraphs 到本地编辑缓冲，不直接改 `draft`。支持增删段/改正文/改出处/标题；保存前不把缓冲写回草稿展示（`cancel-draft-edit` 还原）。
4. 保存：调用 `buildRevisePayload(draft, editTitle, editParagraphs)` → `api.reviseDraft(bookId, draft.id, payload)`；成功把返回值设为当前草稿、退出编辑、清 ack、`loadVersions()`；若保存成功产生新草稿且旧版仍被选中，显示 `draft-not-selected-hint`（「新版本尚未入书，预览仍使用已确认版本 vN；确认这一版后才会替换」）；不自动调用 confirm。失败：`ApiError` 状态 409/code `EB-40902` → 在编辑区显示后端 message「成稿已有更新版本，请重新载入」并显示 `reload-draft` 按钮（点击后重新拉版本、选最新、退出编辑、清 ack、清错误）；400 显示原因并保留缓冲；其他错误同 error alert。不要在本地把失败稿算作新版本。
5. 确认草稿：仅当 `draft.version === versions[0].version`（最新）允许作为确认目标（历史只读不可确认，防止把旧版当新版误确认；但当前 final 指向旧版时已确认入书标签仍如实展示它）；若 `needsPendingAcknowledgement(draft)` 为真且 `ackPending` 未勾选，禁用 `confirm-draft` 并提示「请先对照原文核对这一版」；勾选后启用。调用 `api.confirmFinal(bookId, storyId, { source:'DRAFT', draftId: draft.id })`，成功刷新 finals（或更新该项）、清错误、提示「已确认 vN 入书」；若返回/状态显示当前草稿已选中，显示 `current-final-badge` 与禁用/隐藏确认按钮（二者选一但要明确已确认）；重复确认不报错。`confirm-original` 可在已确认使用原话标签（及无草稿时的候选区域提示）调用 `{source:'ORIGINAL'}`，成功同样刷新状态并展示已确认原话。
6. 待确认选中态 `ackPending` 在切版本/回到旧版/重新载入/保存成功时重置；切换版本不自动确认。错误显示使用 `el-alert` 或 inline，`confirmation-error` 不要被 toast 自动消失掩盖。
7. 保留顶部「做成书看看」路由 `/books/${bookId}/preview`；页面文案继续遵守非商业化、不夸大 AI。

**Steps**

1. RED：先写/扩展 Playwright 用例骨架或组件手动测试断言上述关键状态——推荐直接在 5.3 的 E2E 之前先加一个临时最小 E2E：①生成草稿后出现三标签；②点编辑改标题/段/新增段保存→版本列表出现 v2 且当前 draft.version=2、编辑缓冲生效；③若待确认，未勾选 `confirm-draft` 为 disabled，勾选后可点；④确认后显示当前已入书徽标。运行该 E2E（服务/前端启动方式见 5.3）看 RED（选择器/功能尚不存在）。若 E2E 启动成本高，可先运行 `pnpm build` 得到缺失符号失败作为单元级 RED，并保留 5.3 的 UI RED 记录；不得跳过 RED 记录。
2. GREEN：实现 DraftView（与可选子组件）及样式；确保 `ApiError` 的 message/code/status 可见（如类型未暴露则读现有 client 错误结构，不新建解析层）；所有 click 处理异步错误捕获，不产生未处理 promise rejection。`editParagraphs` 用稳定本地 key（如数组索引临时 id，提交时只取 text/sourceQuote）以正确渲染增删。服务端仍负责最终校验/标记，前端不自己追加 `[待确认]` 冒充服务端结果（展示以返回的 `paragraph.text` 为准）。
3. 运行 `cd app; pnpm test -- src/lib/finalSelection.test.ts; pnpm build` 全绿，手工用本地服务+前端快速走一遍（或等 5.3 E2E）；`git commit -m "feat(draft): 5.2 成稿页支持修订与最终稿确认"`。

### 5.3 成稿→确认→预览 Playwright 主链

**Files**

- 修改 `app/e2e/desktop/full-chain.spec.ts`（既有主链，注意保留旧断言兼容）
- 或新增 `app/e2e/desktop/draft-to-preview.spec.ts`（如新增需确认 `playwright.config.ts` 项目匹配，不重复起服务）
- 视需要修改测试夹具/辅助函数（仅测试文件，不改业务行为来迁就选择器）

**Interfaces**

- 通过真实浏览器走真实后端（不 mock API）；用 UI 操作完成生成草稿→编辑保存 v2→核对并确认→切预览生成→切原话再预览；可额外用 `page.request` 只读核对 finals 以防 UI 误标；PDF 正文精确断言由 4.3 服务端 E2E 承担，此处断言下载响应非空、`content-type: application/pdf`、按钮/页数出现。

**Steps**

1. RED（若 5.2 已写最小骨架则扩到完整场景并先看到失败断言）：按现有 `full-chain.spec.ts` 登录/建书/讲述夹具，在一个干净用户下：①生成第一版（含至少两段；若第一版没有待确认段，则编辑新增/改写一段使其为待确认）→打开编辑，改标题并改写一段、可能删除/新增段→保存→版本列表 v2 被选中、旧 v1 仍在；②确认前：有 pending 时 `confirm-draft` disabled，勾选 `ack-pending-confirmations` 后启用；若 v1 先确认过 v2 not-selected hint 要出现——按场景顺序设计：先生成 v1→确认 v1（如 pending 则勾选）→编辑保存 v2→断言旧版仍生效+`draft-not-selected-hint` 文案出现→确认 v2→徽标/已确认入书显示 v2；③预览页：来源汇总显示「已确认成稿 1 篇」「尚未确认，暂按原话 0 篇」等与当前书篇数一致，点 `render-preview` 得 `preview-pages`≥1、`download-pdf` 可见，响应 content-type PDF（如用 download 事件）；④回成稿页切「已确认使用原话」点 `confirm-original`；⑤回预览页：汇总变为「使用讲述原话 1 篇」「已确认成稿 0 篇」，再点生成仍成功；整个过程无 `console` error / `pageerror`。运行 `cd app; pnpm e2e -- --project=<desktop 项目名> <spec 文件>`（按实际脚本/项目名填写）看 RED/新增断言失败。
2. GREEN：若失败来自 UI 小问题修 5.2 实现并回补单测；若来自选择器稳定问题用 `data-testid`/角色定位而非脆弱样式。不要用 `page.request` 绕过 UI 完成关键动作。
3. 复跑该用例与既有 `full-chain.spec.ts` 全绿；`git commit -m "test(book-render): 5.3 覆盖成稿到预览的界面主链"`。

## 6. 预览页、文档同步与整体验证

### 6.1 预览页最终稿来源统计与重新生成

**Files**

- 修改 `app/src/views/PreviewView.vue`
- 更新 `app/src/lib/finalSelection.test.ts`（如补充纯函数边界用例）
- 可选新增 `app/e2e/desktop/preview-source.spec.ts` 或在 5.3 场景内断言

**Interfaces**

- 使用 `api.listFinals(bookId)` + `finalSourceSummary`；新增 testid：`final-source-summary`、`final-count-draft`、`final-count-original`、`final-count-unconfirmed`、`final-count-unavailable`（无坏引用可条件渲染）；保留 `render-preview`、`download-pdf`、`preview-pages`。

**UI 行为**

1. `onMounted` 调 `loadFinals()` 并捕获错误显示（finals 加载失败不阻塞仍可尝试生成，但显示提示；成功渲染后刷新 finals）。汇总条展示「已确认成稿 N 篇」「使用讲述原话 M 篇」「尚未确认，暂按原话 K 篇」；`unavailable > 0` 时显示独立告警「有确认成稿不可用，重新生成会失败，请回成稿页重新确认」。所有计数为 0 也可正常显示，页面数据仅来自后端，不臆测。
2. `render()`：设置 loading、清旧 error；先清空旧 PDF（`blobUrl` revoke + 置空、pages=0）再请求，避免失败后还展示过期 PDF；成功设置 blob/pages 并调用 `loadFinals()`；失败显示 `Error.message`，若 `code==='EB-40903'` 显示后端中文可操作提示（保持不回退）。`onBeforeUnmount` 仍释放 blob。
3. 文案：页眉说明改为「按当前最终稿选择生成校对预览，修改后需重新生成」；将「精装预览」去掉，改「170 × 240mm · 校对预览」；空态提示「每次生成都会按当前最终稿选择重排；改了成稿或确认选择后，再点一次生成」。

**Steps**

1. RED：在 5.3 的 E2E 中途断言 `final-source-summary` 文案（未确认→「已确认成稿 0 篇 / 尚未确认，暂按原话 N 篇」→确认草稿后重生成→「已确认成稿 1 篇」→切原话后→「使用讲述原话 1 篇」）；若测试先写则运行看 RED。纯函数边界（unavailable 单独计数且不计入 unconfirmed）在 Vitest 补充并先看失败（若函数已在 5.1 实现则写一个会失败的新断言前确认它尚未支持——否则 RED 以 E2E 缺失汇总元素为准，不伪造单元 RED）。
2. GREEN：实现 PreviewView 汇总/加载/清空旧预览与失败处理；样式与现有卡片/提示一致；不删既有下载和页数逻辑。
3. 复跑 `pnpm test`、`pnpm build` 与相关 E2E 全绿；`git commit -m "feat(book-render): 6.1 预览页展示最终稿来源与重新生成"`。

### 6.2 文档与能力进度同步

**Files**

- 修改 `docs/04-数据模型与接口契约.md`（成稿实现口径附近：补充 V7 `eb_story_confirmation` 字段/唯一键/只追加；修订/确认/查询三个接口示例与错误码 EB-40902/EB-40903）
- 修改 `docs/05-AI能力设计.md`（实现进度处更新成稿人工修订与确认入书已落地；保留待核对/出处约束口径）
- 修改 `README.md`（当前阶段/功能清单补一句成稿修订与最终稿入书预览）
- 修改 `ROADMAP.md`（成稿/全链相关条目备注现状，不把未验证事项写成完成）
- 修改 `openspec/changes/connect-drafts-to-preview/tasks.md`（实现期每完成一条即把对应 `- [ ]` 改 `- [x]`，由实际执行者在每个任务 GREEN 后更新；本任务做最终核对）

**Interfaces**

- 文档事实以实际实现/测试结果为准，不预先填写尚未通过的门禁结果；接口路径/字段/错误码与 design D5 完全一致。

**Steps**

1. 文档门禁先检查现状：`python scripts/check_links.py` 记录基线（预计 0 坏链）。
2. 按实际已实现内容更新四份文档，使用相对链接（路径/锚点须存在）；在 docs/04 写清「确认记录只追加；同选择幂等；改选追加 revision；预览坏引用 409 EB-40903 不回退」；docs/05/README/ROADMAP 更新已实现范围，测试数暂不写死或只写本次可验证事实（最终数字在 6.3 验证后回填如有需要）。
3. 运行 `python scripts/check_links.py` 断言无坏链；人工核对 README/ROADMAP 无商业化文案、P1 未把 ASR 写入主流程；`git commit -m "docs(connect-drafts-to-preview): 6.2 同步成稿确认契约与进度"`。

### 6.3 全量验证、规格核对与收尾记录

**Files**

- 无产品代码改动（只允许修复验证暴露的问题，若改动须回到对应任务补测试并另提交；更新 `openspec/changes/connect-drafts-to-preview/tasks.md` 勾选）

**Steps**

1. 规格门禁：`openspec validate connect-drafts-to-preview --strict`；`openspec status --change connect-drafts-to-preview --json` 确认四工件 done；`openspec instructions apply --change connect-drafts-to-preview --json` 获取 apply 要求。
2. 后端：`cd server; ./mvnw -B verify`，记录真实测试数/失败数；若真实 LLM 冒烟默认排除则说明；另以 `grep -R "new PreviewStory" server` 检查无把段落拼成单串的旧用法；`git status --short` 核对无意外产物。
3. 前端：`cd app; pnpm -r lint && pnpm -r test && pnpm -r build`（如根 package.json 无 `-r` 脚本则用 `pnpm lint && pnpm test && pnpm build`，两者都按实际输出记录）；运行 `pnpm e2e`（桌面全链 + 新主链 + 现有移动/窄屏用例）全部通过；如有视觉/控制台告警逐条核实。
4. 文档与配置：`python scripts/check_links.py` 0 坏链；如仓库有 `docker compose -f deploy/docker-compose.yml config` / `reuse lint` 可按环境运行；至少执行 check_links。
5. 对照 `specs/draft/spec.md`、`specs/book-render/spec.md` 每个 Scenario 与 4/5/6 的断言映射逐条确认，全部 `tasks.md` 条目为 `[x]`；`git log --oneline --graph -10`、`git status --short` 留档。
6. 触发代码评审（`requesting-code-review` 可用则用，否则按等价人工清单：逐任务 diff 审阅 + 全量测试证据 + 规格场景核对），处理 Critical/Important；提交 `chore(connect-drafts-to-preview): 6.3 记录全量验证结果`（只提交 tasks/必要验证记录，不提交测试产物/日志大文件）。
7. 向用户汇报并停在合并前：给出验证命令真实结果、未决风险/偏离，等待用户选择本地合并 / 推送开 PR / 保留分支；不擅自合并、推送、打 tag、发布、归档。

## 依赖关系与并行

- 1.1/1.2 可先后；1.3/1.4 依赖 1.1 的仓储接口（1.2 可与 1.3 并行，若使用多 agent 须不共享文件）。
- 2.1 依赖 1.2/1.4；2.2 依赖 1.1/1.3；2.3 依赖 2.2；3.1 依赖 2.1+2.3（错误码）；3.2 依赖 2.2+2.3；3.3 依赖 3.1+3.2。
- 4.1 先做（PreviewStory/渲染器），4.2 依赖 2.2+4.1，4.3 依赖 3.3+4.2。
- 5.1 可与后端 3.x 并行（只改前端 API/lib）；5.2 依赖 5.1 与后端接口可用；5.3 依赖 5.2 和 4.2；6.1 依赖 5.1/3.2；6.2 在所有功能实现后；6.3 最后。
- 共享文件（`DraftController`、`Views`、`PreviewService`、`ApplicationConfig`、`DraftService`、`DraftParagraph`、`DraftView.vue`）的任务不得并行执行；按上述编号串行推进。
