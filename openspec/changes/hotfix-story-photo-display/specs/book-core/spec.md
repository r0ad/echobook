## ADDED Requirements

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
