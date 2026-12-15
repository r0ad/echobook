# book-core Specification

## Purpose

TBD - created by archiving change bootstrap-p0-skeleton. Update Purpose after archive.

## Requirements

### Requirement: 创建书

系统 SHALL 允许当前用户创建一本书，必填标题（1–80 字），可选副标题与献词；创建者为 Owner，并自动成为成员。

#### Scenario: 成功建书

- **WHEN** 客户端提交 `{"title":"给妈妈的书"}`
- **THEN** 返回 HTTP 201 与书对象，包含 `id`、`title`、`status="drafting"`、`createdAt`

#### Scenario: 标题为空

- **WHEN** 客户端提交 `{"title":"   "}`
- **THEN** 返回 HTTP 400 与业务码 `EB-40001`

### Requirement: 写一段文字讲述

系统 SHALL 允许在书下创建文字讲述，内容 20–5000 字，状态为 `draft` 或 `done`；`done` 时必须已满足最小字数。

#### Scenario: 保存草稿

- **WHEN** 客户端提交 20 字以上内容且 `status="draft"`
- **THEN** 返回 HTTP 201，讲述状态为 `draft`，并记录 `wordCount`

#### Scenario: 内容过短

- **WHEN** 客户端提交少于 20 字的内容
- **THEN** 返回 HTTP 400 与业务码 `EB-40002`

### Requirement: 上传照片

系统 SHALL 接受 JPEG/PNG（WebP 留 P1），单文件不超过 10 MB，保存到本地存储并记录 `sha256`、宽高与 MIME；非图片或超限文件 SHALL 被拒绝。

#### Scenario: 上传成功

- **WHEN** 客户端以 multipart 上传 1 MB 的 JPEG
- **THEN** 返回 HTTP 201 与资产对象，包含 `id`、`url`、`mime`、`size`

#### Scenario: 拒绝超限

- **WHEN** 客户端上传 11 MB 的文件
- **THEN** 返回 HTTP 413 与业务码 `EB-41301`

### Requirement: 查询书与讲述

系统 SHALL 允许书成员查询自己可访问的书列表、单本书详情与讲述列表；非成员访问 SHALL 返回 404（不泄露资源存在性）。

#### Scenario: 查询自己的书

- **WHEN** 当前用户请求 `GET /api/v1/books`
- **THEN** 只返回该用户作为成员的书籍，按 `updatedAt` 倒序

#### Scenario: 非成员访问

- **WHEN** 用户请求自己不是成员的书
- **THEN** 返回 HTTP 404 与业务码 `EB-40401`

### Requirement: dev-lite 种子数据

系统 SHALL 在 `dev-lite` profile 启动时准备一个演示用户与一本示例书，使新环境无需手工造数即可调用 API。

#### Scenario: 首次启动

- **WHEN** 空库以 `dev-lite` 启动
- **THEN** 存在演示用户 `demo@echobook.local` 与其一本示例书，重复启动不产生重复数据

### Requirement: 按书列出照片元数据

系统 SHALL 允许书成员通过 `GET /api/v1/books/{bookId}/assets` 读取该书已上传照片的元数据列表，列表项 SHALL 包含 `id`、`bookId`、`filename`、`mime`、`size`、`width`、`height`、`url`，并按上传时间倒序排列。列表 SHALL 只返回本书的照片，不包含其他书照片；未登录访问 SHALL 返回 401，非成员访问 SHALL 返回 404 且不泄露资源存在性。照片二进制仍通过需要认证的下载接口获取，列表接口不提供匿名公开访问。

#### Scenario: 成员读取本书记忆照片列表

- **WHEN** 已登录的书成员请求 `GET /api/v1/books/{bookId}/assets`
- **THEN** 返回 HTTP 200 与统一响应信封，按上传时间倒序包含该书全部照片元数据
- **AND** 不包含其他书的照片

#### Scenario: 非成员读取照片列表

- **WHEN** 已登录但不是该书成员的用户请求 `GET /api/v1/books/{bookId}/assets`
- **THEN** 返回 HTTP 404 与业务码 `EB-40401`

#### Scenario: 未登录读取照片列表

- **WHEN** 未携带有效身份凭据的请求访问 `GET /api/v1/books/{bookId}/assets`
- **THEN** 返回 HTTP 401，不返回任何照片元数据
