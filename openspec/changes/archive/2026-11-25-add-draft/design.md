# Design — add-draft

## 目标

用最小、可重复的路径把「讲述 → 成稿」跑通：契约先锁死出处与版本，生成器可替换。P1 先接确定性 stub，下一片再接模型，不改 HTTP 与领域契约。

## 领域模型

`server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/`

- `Draft` record：`id, bookId, storyId, version, title, status, generatedBy, createdAt`
  - `status`：`DRAFT`（P1 只有这一态；`CONFIRMED`/`EDITED` 留给后续切片）
  - 不变量：`title` 去空白后 1–80 字；`version >= 1`
- `DraftParagraph` record：`id, draftId, orderNo, text, sourceQuote, needsConfirmation, createdAt`
  - 不变量：`text` 1–2000 字；`sourceQuote` 1–1000 字；`needsConfirmation=true` 时 `text` 必须以 `[待确认]` 结尾
- `DraftRepository`：
  - `save(Draft draft, List<DraftParagraph> paragraphs)`
  - `findById(String draftId)` → `Optional<DraftWithParagraphs>`（含段落）
  - `listByStory(String storyId)` → `List<Draft>`（不含段落，按 version 倒序）
  - `nextVersion(String storyId)` → `int`（无版本时 1）
- `DraftGenerator` 端口：`GeneratedDraft generate(GenerateDraftInput input)`
  - `GenerateDraftInput(bookTitle, storyContent)`
  - `GeneratedDraft(title, List<GeneratedParagraph>)`
  - `GeneratedParagraph(text, sourceQuote, needsConfirmation)`

## 应用层

`DraftService(BookRepository, StoryRepository, DraftRepository, DraftGenerator, Clock)`

- `generate(userId, storyId)`：
  1. 取讲述，取书；非成员 → `NOT_FOUND`
  2. `version = repository.nextVersion(storyId) + 1`（首次 1）
  3. `generator.generate(...)`；对每段做 `sourceQuote` 子串校验（`story.content().contains(quote)`），不通过则丢弃
  4. 有效段落为空 → `BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "成稿生成失败：没有可回溯原话的段落")`
  5. 段落序号从 1 递增；`needsConfirmation` 段落补 `[待确认]` 后缀（若尚未有）
  6. 保存并返回 `DraftWithParagraphs`
- `get(userId, draftId)`：查成稿 → 查书的成员 → 非成员 `NOT_FOUND`
- `listVersions(userId, storyId)`：成员校验后返回倒序版本

## 基础设施

`V4__draft.sql`：

```sql
CREATE TABLE eb_draft (
  id           VARCHAR(36) PRIMARY KEY,
  book_id      VARCHAR(36) NOT NULL,
  story_id     VARCHAR(36) NOT NULL,
  version      INT NOT NULL,
  title        VARCHAR(80) NOT NULL,
  status       VARCHAR(20) NOT NULL,
  generated_by VARCHAR(40) NOT NULL,
  created_at   TIMESTAMP NOT NULL,
  CONSTRAINT uk_eb_draft_version UNIQUE (story_id, version)
);
CREATE INDEX idx_eb_draft_book ON eb_draft (book_id, created_at);

CREATE TABLE eb_draft_paragraph (
  id                 VARCHAR(36) PRIMARY KEY,
  draft_id           VARCHAR(36) NOT NULL,
  order_no           INT NOT NULL,
  paragraph_text     VARCHAR(2000) NOT NULL,
  source_quote       VARCHAR(1000) NOT NULL,
  needs_confirmation BOOLEAN NOT NULL,
  created_at         TIMESTAMP NOT NULL,
  CONSTRAINT uk_eb_draft_paragraph UNIQUE (draft_id, order_no)
);
```

- 列名用 `paragraph_text`（`text` 在 H2 是类型名，避免保留字坑）。
- `JdbcDraftRepository.save` 标 `@Transactional`（基础设施层），同一事务写主表 + 段落表；避免半成品。
- 查询用两条 SQL：主表 + 段落按 `order_no`；不做 N+1 拼接。

## 生成器（P1 stub）

`StubDraftGenerator`（application 层，无 Spring 注解）：

1. 按 `。！？!?；;\n` 切句，去首尾空白与句末标点，丢弃 < 2 字的句子。
2. 标题 = 第一个句子截到 14 字；若为空用「一段往事」。
3. 段落 = 每 1–2 句一段，最多 5 段；`text` 为这些句子按原顺序用「，」连接并补句号；`sourceQuote` 为同批句子的原文连续片段（用原句直接拼接，保证是原文子串）。
4. `needsConfirmation` 恒为 `false`（stub 不改写、不补事实）；后续 LLM 生成器按需置真。
5. 确定性：同输入同输出，便于 E2E 断言。

## HTTP

`DraftController`（`/api/v1`）：

| 方法 | 路径 | 返回 |
|---|---|---|
| POST | `/stories/{storyId}:generate-draft` | 201 `DraftView`（含 paragraphs） |
| GET | `/drafts/{draftId}` | 200 `DraftView` |
| GET | `/stories/{storyId}/drafts` | 200 `[{id,version,title,createdAt}]` |

- 用户解析沿用 `CurrentUserResolver`（`X-Demo-User`）。
- 视图：`DraftView(id, bookId, storyId, version, title, status, createdAt, paragraphs[])`；段落视图 `(orderNo, text, sourceQuote, needsConfirmation)`。

## 错误与边界

- 未知用户：401 `EB-40101`；非成员：404 `EB-40401`；讲述不存在：404 `EB-40401`。
- 生成器异常 / 无有效段落：503 `EB-50301`（复用既有码，语义为「生成不可用」）。
- 标题为空：生成器兜底「一段往事」，不返回 400。

## 测试策略

- 单元：`DraftTest`（标题/段落不变量）、`StubDraftGeneratorTest`（切句、标题长度、出处是原文子串、上限 5 段）。
- 应用：`DraftServiceTest`（成员校验、版本递增、坏出处丢弃、全坏→503、待确认后缀）。
- 持久化：`JdbcDraftRepositoryTest`（保存+查询、版本唯一、段落顺序、列表倒序）。
- 表现层：`DraftControllerTest`（standalone MockMvc：201/200/列表/非成员 404）。
- HTTP E2E：`DraftE2ETest`（随机端口 + HttpClient：建书→讲述→生成→按 id 查→校验 quote 在原文→再生成 version+1→列表 2 版→非成员 404）。
- 真实 LLM：本切片不接模型，故不加 `real-llm`；生成器端口已就位，下一片 `add-draft-llm` 补真实冒烟。

## 备选与取舍

- **存 JSON 而不是段落表**：查询与逐段校对都要按段落走，表更直接；代价是迁移多一张表。
- **生成即覆盖**：违背「旧版可查」，不做。
- **直接接 DeepSeek**：会把「出处校验」与「模型不稳定」混在一起，E2E 不可重复；先 stub 锁契约。
