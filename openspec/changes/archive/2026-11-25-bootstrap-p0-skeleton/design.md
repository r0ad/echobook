# Design

## 目标与范围

本次 change 只做「能构建、能启动、能验证」的 P0 骨架 + P1 第一段闭环（书 → 文字讲述 → 照片）。会话、记忆、成稿、整理、PDF、四端客户端都不在本次范围；模块与接口只为它们留出扩展点。

## 架构

```text
eb-common          ApiResponse / ErrorCode / BusinessException / Ids / Text
   ↑
eb-domain          Book / Story / Asset / Member + Repository 端口（零框架依赖）
   ↑
eb-application     BookService / StoryService / AssetService（事务边界、权限校验）
   ↑                         ↑
eb-infrastructure  Jdbc 仓储 / 本地文件存储 / 配置
   ↑
eb-presentation    Controller / DTO / 异常处理 / RequestIdFilter / CurrentUserResolver
   ↑
eb-bootstrap       Application / application.yml / Flyway / dev-lite 种子
```

依赖只能向上；`eb-domain` 不出现 `org.springframework`、`org.mybatis`、`software.amazon`、`jakarta.servlet`。

## 关键决策

1. **持久化用 Spring JDBC（`JdbcClient`），P0 不引 MyBatis-Plus。**
   因为本次只有 5 张表、仓储接口已按端口设计，JdbcClient 足够且能让 domain 保持零注解。代价是后续复杂查询要手写 SQL；等 P1 查询变多时再评估引入 MyBatis-Plus（在独立 change 中做，避免骨架期背框架）。
2. **主键用 UUID 字符串（`VARCHAR(36)`），不用自增。**
   因为 H2（dev/test）与 MySQL（部署）行为一致，插入前即可知道 ID，测试断言稳定。
3. **响应信封由 Controller/异常处理器显式返回，不用 `ResponseBodyAdvice` 全局包装。**
   因为静态资源、actuator、文件下载不能套信封；显式返回更可控。`requestId` 从 `RequestContext` 取，Filter 统一写入 MDC。
4. **dev-lite = H2 内存库 + 本地磁盘存储 + 固定种子用户。**
   一条命令可启动，测试与演示不依赖外部服务；生产用 `SPRING_PROFILES_ACTIVE=prod` + MySQL + S3/OSS（本次只留配置位）。
5. **上传只收 JPEG/PNG，最大 10 MB。**
   WebP 要额外解码库才能取宽高，P0 先不做；`docs/09` 的 TwelveMonkeys 方案留给 P1。
6. **鉴权只做占位。**
   `X-Demo-User`（缺省 `demo@echobook.local`）解析当前用户，未知用户 401；Sa-Token 接入是后续 change。理由：本次要验证的是业务闭环，不是认证协议。
7. **照片存储走 `AssetStorage` 端口，本地实现落 `data/uploads/`。**
   后续 S3/OSS 只加适配器，不动 application。

## 数据模型（V1）

- `eb_user(id, email UNIQUE, display_name, created_at)`
- `eb_book(id, title, subtitle, dedication, owner_id, status, created_at, updated_at)`
- `eb_book_member(book_id, user_id, role, created_at)` 主键 `(book_id,user_id)`
- `eb_story(id, book_id, author_id, content TEXT, status, word_count, created_at, updated_at)`
- `eb_asset(id, book_id, uploader_id, filename, mime, size_bytes, sha256, width, height, storage_key, created_at)`

状态：`book.status ∈ {drafting, ready}`；`story.status ∈ {draft, done}`；`member.role ∈ {owner, collaborator, storyteller, reader}`。

## API 契约

统一响应：`{ "code": "0", "message": "ok", "data": {...}, "requestId": "..." }`；错误码见 `ErrorCode`。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/v1/meta` | 应用名、版本、profile、能力 |
| GET | `/api/v1/books` | 当前用户的书（按 updatedAt 倒序） |
| POST | `/api/v1/books` | 建书 `{title, subtitle?, dedication?}` |
| GET | `/api/v1/books/{bookId}` | 书详情（成员可见） |
| POST | `/api/v1/books/{bookId}/stories` | 写讲述 `{content, status?}` |
| GET | `/api/v1/books/{bookId}/stories` | 讲述列表 |
| POST | `/api/v1/books/{bookId}/assets` | multipart `file`，上传照片 |
| GET | `/api/v1/assets/{assetId}` | 读取照片（成员可见） |

校验：标题 1–80；讲述 20–5000 字（按去空白后的字符数）；`status=done` 时同样至少 20 字；上传类型白名单与 10 MB 上限。

## 错误码

`0` 成功；`EB-40000` 请求非法；`EB-40001` 校验失败；`EB-40002` 讲述过短；`EB-40101` 未认证；`EB-40401` 不存在；`EB-41301` 文件超限；`EB-41501` 类型不支持；`EB-50000` 服务器内部错误。

## 测试策略

- `eb-common`：ApiResponse 工厂、错误码序列化。
- `eb-domain`：ArchUnit 守护（domain 类不依赖框架）。
- `eb-application`：用内存 Fake 仓储测建书/讲述/权限/字数边界。
- `eb-presentation`：`@SpringBootTest + MockMvc`，H2 + 临时目录存储，覆盖成功、400、401、404、413。
- 全量 `./mvnw -B verify` 作为唯一验收命令。

## 风险

- H2 与 MySQL 的 DDL 差异：只用两者都支持的 `VARCHAR/BIGINT/TEXT/TIMESTAMP/PRIMARY KEY`，不写 `ENGINE`、`COMMENT`、`AUTO_INCREMENT`。
- Boot 3.5.16 与 Maven 3.9.16 版本较新：用 Wrapper 固定，CI 与本地一致。
- 后续接 Sa-Token 时 `CurrentUserResolver` 会替换：接口留在 presentation 一层，替换面小。
