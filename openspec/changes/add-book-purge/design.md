# Design: add-book-purge

## Request Flow

浏览器 → `GET /api/v1/books/{bookId}/archive` → 成员鉴权与快照 → `StreamingResponseBody` 写入 ZIP。响应不缓冲全部照片，先从 `archive.json` 开始，再逐个写入照片。旧 `GET /export` 继续返回原有 JSON，客户端按需迁移。

## Archive Contract

- 文件名：`echobook-<bookId>.echobook`，MIME：`application/zip`。
- 根条目：`archive.json`，`formatVersion = 2`。包含原有导出的书籍/讲述/记忆/大纲/成稿结构与新增 `assets`。
- 照片条目：`photos/<safeId>.<png|jpg>`。`safeId` 只接受字母数字、下划线和连字符；异常标识使用 SHA-256 派生的安全名称。
- 每个 `assets` 条目含 `id`、`filename`、`mime`、`sizeBytes`、`sha256`、`width`、`height`、`createdAt`、`path`。不包含 `storageKey` 和 `uploaderId`。
- 原文件名只进 JSON，UTF-8 ZIP 条目名不受其控制，防止 ZIP 路径穿越。

## Failures and Concurrency

在开始流式响应前完成鉴权、书籍导出与照片元数据快照，因此权限错误和缺失仍返回正常 HTTP 错误。逐张读出时校验长度与 SHA-256；缺失或损坏则中止流，客户端得到明确失败/无效 ZIP，而不会得到替代数据。并发永久删除可能使正在进行中的流在启动后中止；已下载的包不包含其他书籍内容。前端只有拿到完整成功响应才触发下载并提示成功。

## Why a New Endpoint

直接替换 `/export` 会破坏已有 JSON 消费方。新增 `/archive` 保留既有行为，文档和前端同步指向更完整的档案包。该方法不改变权限模型，不新增依赖或数据库结构。
