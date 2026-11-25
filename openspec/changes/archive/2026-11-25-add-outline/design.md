# 设计：add-outline

## 上下文

- 设计依据：`docs/14-书籍整理方案.md`（三层模型、12 主题、编排五步）、`docs/04`（目录表与 API 草案）。
- 现有代码：`Story`/`StoryRepository.findByBookId`、`BookService.requireMember`、`ApiResponse`/`BusinessException`、`JdbcClient` 仓储、Flyway V1–V4。
- P1 文字+照片；用户已有 3 个切片（讲述、会话、记忆、成稿）的 HTTP E2E。

## 决策

### D1 主题枚举与确定性归类

`OutlineTheme` 固定 12 值，顺序即章节顺序。`KeywordOutlineThemeClassifier` 按主题关键词表匹配讲述正文，命中多个时取"命中词数最多、主题顺序靠前"的一个；一个不命中进 `UNSORTED`（只在响应里显示，不建章）。P1 单主题、无置信度；多标签/embedding/LLM 投票留到 P2，避免在确定性 E2E 里引入模型波动。

### D2 目录存储

新建 `eb_outline_version(book_id, version, created_at)` 与 `eb_outline_node(id, book_id, version, type, theme, parent_id, story_id, order_no, title, created_at)`。`type` 取 `chapter`/`story`；章节点 `theme` 有值、`story_id` 为空；篇节点 `parent_id` 指向章、`story_id` 指向讲述。同一版本内 `story_id` 唯一。版本号 = `MAX(version)+1`，生成在单个事务里写版本行 + 全部节点。

### D3 领域与端口

- `OutlineTheme`（含中文名与顺序）、`OutlineNodeType`。
- `OutlineNode` record：id/bookId/version/type/theme/parentId/storyId/orderNo/title/createdAt。
- `Outline` record：bookId/version/nodes/createdAt，派生 `chapters()`、`gaps()`、`storyIds()`。
- `OutlineRepository`：save(Outline)、find(bookId, version)、findLatest(bookId)、nextVersion(bookId)。
- `OutlineGenerator`：`generate(OutlineGenerationInput)` → `GeneratedOutline(List<GeneratedChapter>)`；P1 为关键词实现。

### D4 服务与接口

`OutlineService(BookRepository, StoryRepository, OutlineRepository, OutlineGenerator, Clock)`：
- `generate(userId, bookId)`：成员校验 → 读全部讲述 → 生成 → 事务保存 → 返回最新 Outline。
- `get(userId, bookId, Integer version)`：成员校验 → 指定版本或最新；无目录返回 404。

HTTP：
- `POST /api/v1/books/{bookId}/outline:generate` → 200，返回目录视图。
- `GET /api/v1/books/{bookId}/outline?version=` → 200，同上。

视图字段：`bookId, version, createdAt, totalStories, chapters[{theme, title, count, stories[{id, preview, createdAt}]}], gaps[]`。

### D5 测试策略

- 领域单测：主题顺序、章节派生、缺口、篇目排序。
- 归类器单测：12 主题关键词、未命中、优先级。
- 服务单测（内存仓储）：成员校验、版本递增、空书、幂等结构。
- 仓储测试（H2 + Flyway）：保存/读取/最新版本/版本隔离。
- HTTP standalone：200/404/401 与 JSON 形状。
- HTTP E2E（RANDOM_PORT）：建书 → 3 条不同主题讲述 → 生成（v1）→ 断言章节/缺口 → 再生成（v2）→ 旧版仍可读 → 非成员 404。

## 风险

- 关键词归类会误判（如"母亲在厂里"同时命中父母/职业）——P1 接受，响应暴露 theme 供人工覆盖（覆盖能力后续切片）；E2E 只用边界清晰的样例。
- 12 主题写死为枚举——后续增删主题需要迁移；P1 接受，版本化目录不回溯改写旧版。
