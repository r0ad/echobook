# Design

## 1. 目标与非目标

本切片只做「可核对的书籍记忆」最小闭环：抽取 → 待确认 → 确认/忽略 → 书级查询。不做向量检索、不做上下文包注入、不做 LLM 抽取（留到后续 change），也不改 `conversation` 的行为规格。

## 2. 领域模型

```text
MemoryType    PERSON | PLACE | EVENT | QUESTION
MemoryStatus  PENDING | CONFIRMED | DISMISSED

Memory
  id, bookId, storyId
  type, value, normalizedValue
  quote            // 讲述正文的连续子串，逐字
  status, createdAt, updatedAt
```

不变量：

1. `quote` 必须是 `story.content` 的子串（忽略首尾空白后判断），否则该条不落库。
2. 同一 `storyId + type + normalizedValue` 只有一条记录；`normalizedValue` = 去首尾空白、内部连续空白折叠、ASCII 转小写。
3. 状态只能 `PENDING → CONFIRMED` 或 `PENDING → DISMISSED`；重复确认/忽略幂等。
4. 书级隔离：`bookId` 来自讲述所属的书，客户端不能改。

## 3. 抽取器

端口 `MemoryExtractor`：

```java
List<CandidateMemory> extract(ExtractionInput input);
record ExtractionInput(String bookTitle, String storyContent) {}
record CandidateMemory(MemoryType type, String value, String quote) {}
```

P1 默认实现 `RuleBasedMemoryExtractor`（确定性、无外部依赖）：

- PERSON：命中亲属词（父亲/母亲/爸爸/妈妈/爷爷/奶奶/外公/外婆/哥哥/姐姐/弟弟/妹妹/妻子/丈夫/儿子/女儿），`value`=亲属词，`quote`=包含它的那一句。
- PLACE：命中地点后缀（电影院/公园/学校/医院/车站/村/镇/厂/店/馆/山/河/湖/街/路/巷），取后缀前 2–8 个汉字连同后缀作为 `value`，`quote`=该句。
- EVENT / QUESTION：本切片不抽（返回空），枚举保留。
- 同一句命中多次时按 `type + value` 去重；单条讲述候选上限 20，超出截断。

LLM 抽取器不在本切片；`MemoryExtractor` 端口就是后续替换点，规则实现可被配置替换。

## 4. 持久化

Flyway `V3__memory.sql`：

```sql
CREATE TABLE eb_memory (
  id VARCHAR(36) PRIMARY KEY,
  book_id VARCHAR(36) NOT NULL,
  story_id VARCHAR(36) NOT NULL,
  type VARCHAR(16) NOT NULL,
  value VARCHAR(200) NOT NULL,
  normalized_value VARCHAR(200) NOT NULL,
  quote VARCHAR(1000) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  CONSTRAINT uk_eb_memory_source UNIQUE (story_id, type, normalized_value)
);
CREATE INDEX idx_eb_memory_book_status ON eb_memory (book_id, status);
```

沿用现有约定：不建物理外键、字符串 UUID 主键、`JdbcClient` 手写 SQL。

## 5. 服务与接口

`MemoryService`（构造注入 repository、bookService、storyRepository、extractor、clock）：

- `extract(userId, storyId)`：校验成员（非成员 `NOT_FOUND`）、取讲述；抽取候选；过滤 `quote` 不在原文的；按三元组查重（存在则跳过）；写 `PENDING`；返回该讲述的全部记忆。
- `list(userId, bookId, statuses)`：校验成员；默认 `PENDING,CONFIRMED`。
- `confirm(userId, memoryId)` / `dismiss(userId, memoryId)`：查记忆 → 用 `bookId` 校验成员 → 状态幂等更新。

HTTP：

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/v1/stories/{storyId}:extract-memories` | 抽取，200 + `List<MemoryView>` |
| GET | `/api/v1/books/{bookId}/memories?status=confirmed` | 书级列表，200 |
| POST | `/api/v1/memories/{memoryId}:confirm` | 确认，200 + `MemoryView` |
| POST | `/api/v1/memories/{memoryId}:dismiss` | 忽略，200 + `MemoryView` |

复用现有响应信封与错误码：`EB-40101` 未认证、`EB-40401` 非成员/不存在、`EB-40001` 参数非法。不新增错误码。

## 6. 测试策略

- 单元：`RuleBasedMemoryExtractorTest`（亲属/地点/无候选/去重/上限）、`MemoryServiceTest`（出处过滤、去重保状态、确认幂等、忽略后默认列表不含）。
- 持久化：`JdbcMemoryRepositoryTest`（H2，唯一键冲突、状态过滤、按书查询）。
- HTTP：`MemoryControllerTest`（standalone MockMvc，4 个端点 + 400/404）。
- E2E：`MemoryE2ETest`（RANDOM_PORT，真实 HTTP）：建书 → 讲述含「城南电影院」「父亲」→ 抽取 → 断言两条 pending → 确认地点 → `status=confirmed` 只剩一条 → 忽略人物 → 默认列表不含人物 → 未知用户 401。
- 真实 LLM 不在本切片（对话切片已有 `RealLlmSmokeTest`）。

## 7. 备选与取舍

| 方案 | 取舍 |
|---|---|
| 本切片直接接 LLM 抽取 | 拒绝：E2E 不确定、成本与密钥耦合；规则抽取足够验证「出处/确认/去重」这些真正的规格 |
| REST 用 `PATCH /memories/{id}` 改状态 | 拒绝：确认/忽略是业务动作，动作端点更易审计，也避免客户端传任意状态 |
| 抽取异步化 | 拒绝：P1 单条讲述的规则抽取是毫秒级；异步队列留给 LLM 抽取 |
| 物理外键级联删除 | 拒绝：与现有表一致，不建外键；删书/删讲述的级联在服务层做 |

## 8. 风险

- 规则抽取召回有限，可能漏人/漏地点 → 后续 LLM 抽取补齐，规格不变。
- `quote` 子串校验忽略首尾空白但保留内部空白，避免把跨段引用当合法出处。
- 表唯一键与「重复抽取保持原状态」依赖 `INSERT ... ON CONFLICT` 的 H2/MySQL 差异 → 采用先查后插（同事务），冲突时读已有记录。
