# Proposal

## Why

用户在讲述页上传照片后看到「照片已上传」提示，但缩略图是破图；刷新页面后已保存的照片从页面上消失。事故原因是页面用原生 `<img src>` 请求需要 Bearer 认证的下载接口（返回 401），且页面加载时没有按书重新获取照片列表；这违反了 app-shell 规格「上传后显示缩略图」「展示已保存照片」。

## What Changes

- 后端新增 `GET /api/v1/books/{bookId}/assets`：仅书成员可读取本书记忆照片的元数据列表（按上传时间倒序），不含照片二进制；未登录返回 401，非成员返回 404。下载接口的认证要求保持不变。
- 前端讲述页加载时同时读取照片列表，并通过携带 `Authorization` 头的请求取得图片二进制、以临时对象 URL 展示缩略图，离开页面时释放；上传照片后仅在缩略图真正加载成功后提示「照片已上传」，加载失败显示可读错误。
- 补齐回归测试：服务端列表只在成员范围内返回本书记忆照片元数据；Playwright 真实后端用例断言图片解码成功且刷新后仍可见；更新视觉测试的接口 mock。
- 不改变照片上传格式限制、存储位置、数据库结构或下载接口；不新增依赖；无需单独设计文档（hotfix 最小修复，技术方案见 `design.md`）。

## Capabilities

### New Capabilities

无

### Modified Capabilities

- `app-shell`: 讲述页上传与展示照片时，缩略图必须实际加载成功、刷新/重新进入后仍显示该书已保存照片，加载失败不得显示成功提示。
- `book-core`: 新增按书读取已上传照片元数据的成员接口与权限边界。

## Impact

- 服务端：`AssetRepository`、`JdbcAssetRepository`、`AssetService`、`AssetController` 及对应测试；无数据库迁移。
- 前端：`app/src/api/client.ts`、`app/src/views/BookView.vue`、`app/src/styles/styles.css`、视觉测试 mock 与新增 Playwright 用例；无新增依赖。
- 文档：在 `docs/04-数据模型与接口契约.md` 补充讲述照片列表接口。
