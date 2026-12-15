# Design

## 背景与根因

- `AssetController` 的 `GET /api/v1/assets/{assetId}` 需要 Bearer 认证；`JwtAuthenticationFilter` 对没有 `Authorization: Bearer` 的请求直接返回 401。`BookView.vue` 用原生 `<img :src="api.assetUrl(asset.url)">`，浏览器不会为图片请求附带 `Authorization`，所以上传返回 201 后图片请求仍是 401，显示破图。
- `BookView.vue` 的 `load()` 只加载书与讲述，不加载照片；服务端也没有按书列照片接口。上传只把返回元数据放进当前页面的内存数组，刷新后页面重新挂载得到空数组。
- 现有 `full-chain.spec.ts` 只检查 `asset-thumb` 可见，破图元素同样可见，无法发现该故障。

## 方案

### 1. 服务端：成员专属的照片元数据列表

- `AssetRepository` 新增 `List<Asset> findByBookId(String bookId)`。
- `JdbcAssetRepository` 使用 `JdbcClient` 查询：`SELECT * FROM eb_asset WHERE book_id = :bookId ORDER BY created_at DESC, id DESC`。`eb_asset` 已有 `(book_id, created_at)` 索引，无需迁移。
- `AssetService` 新增 `public List<Asset> listForMember(String bookId, String userId)`：先调用 `books.requireMember(bookId, userId)`（不存在或非成员统一 `NOT_FOUND` / `EB-40401`），再返回 `assets.findByBookId(bookId)`。
- `AssetController` 新增 `@GetMapping("/api/v1/books/{bookId}/assets")`，通过 `currentUser.resolve(request)` 解析用户（未登录 401），返回 `ApiResponse<List<Views.AssetView>>`，复用 `AssetView.of(asset)`（含认证所需的 `url`，不包含 `storageKey` 等内部字段）。
- 既有上传接口与需要认证的下载接口保持不变；不新增匿名可访问的照片 URL，也不把 JWT 放在查询串里。

### 2. 前端：带认证取图并管理临时对象 URL

- `app/src/api/client.ts` 新增：
  - `listAssets(bookId: string): Promise<Asset[]>`，调用 `GET /api/v1/books/${bookId}/assets`，复用 `request`。
  - `assetBlob(path: string): Promise<Blob>`：只接受同源 API 相对路径，拒绝绝对地址、协议相对地址和反斜杠绕行（`EB-40001`，不发起 fetch）；解析后请求 `fetch(apiBaseUrl() + path, { headers: authHeaders() })` 取图；响应非 2xx 时若为 401 调 `handleUnauthorized()`，再抛 `parseError` 的可读错误；成功返回 `response.blob()`。不提供裸 `<img src>` 可直接使用的 `assetUrl` 导出。
- `BookView.vue`：
  - `load()` 先加载书与讲述并立即渲染主体，再单独加载照片列表；照片列表来自服务端，刷新后仍存在。照片列表失败（包括返回非数组）只设 `photoError='照片列表暂时无法加载，请刷新页面重试。'`、`photos=[]`，书标题、篇目、文字讲述输入仍可用。照片列表加载期间禁用照片上传，避免上传与列表载入的竞态。
  - 照片状态用 `photos: PhotoItem[]`（`asset`、`objectUrl`、`state: loading | ready | failed`）与 `photoError` 管理。`loadPhoto(photo, generation)` 调用 `api.assetBlob(asset.url)` 得到 Blob，创建对象 URL 后用 `new Image()` 的 `onload/onerror` 确认实际解码成功才写入 `photo.objectUrl`；每个 `await` 之后检查 `disposed` 与 `loadGeneration`，卸载/重载后在途请求的结果被丢弃且已创建的对象 URL 立即回收，不会重新写回照片数组或弹出成功提示。`onBeforeUnmount` 先置 `disposed=true`、递增代次，再统一 `URL.revokeObjectURL`。
  - 模板在对象 URL 就绪时渲染 `<img :src="photo.objectUrl" :alt="asset.filename" data-testid="asset-thumb" />`，加载中显示同尺寸占位，失败显示失败占位并保留文件名；不再把需要认证的接口 URL 直接交给 `<img>`。模板 `@error` 作为二次兜底回退到失败占位。
  - 上传流程：`const asset = await api.uploadAsset(...)` → 把照片放到列表顶部 → `await loadPhoto(photo, generation)`；仅返回 `null`（已取回且实际解码成功，且组件未卸载/重载）后 `ElMessage.success('照片已上传')`。若上传成功但缩略图失败，设置 `photoError` 与顶部可读错误（含失败原因），不显示成功提示。新照片成功后若仍有其他失败占位，`photoError` 保持“有照片暂时无法显示”的提示，不全清。上传失败/成功后都清空文件输入的 `value`。
  - 列表中的单张照片加载失败时设置 `photoError` 并显示提示，不阻塞文字与篇目区域；页面仍保留失败占位和文件名，用户刷新后可在服务恢复时重试。
- CSS 为 `.photo-loading` 占位保持与缩略图相同尺寸，避免加载过程布局跳动；原有成功后的缩略图尺寸与裁剪不变。
- `app/e2e/visual/visual.spec.ts` 的 `mockApi` 补 `GET /books/b-visual/assets` 返回 `data: []`，保持视觉基线（无照片）不变。

### 3. 测试证据

- 服务端：`AssetServiceTest` 增加成员列表只返回本书、按仓库顺序、非成员/书不存在 404；`ApiIntegrationTest` 的 HTTP 集成用例覆盖未登录 401、成员上传后可列出元数据（不含内部字段）、另一用户非成员 404。使用现有 H2 + MockMvc 测试上下文，不加新依赖。
- 前端：`client.test.ts` 测试 `assetBlob` 发出携带 Bearer 的请求并返回 Blob，以及 401 时触发 `echobook:unauthorized` 事件并抛错；`assetBlob` 非 2xx 抛 ApiError；跨源绝对地址、协议相对地址、反斜杠绕行路径均抛 `EB-40001` 且不调用 `fetch`；`api` 不再导出 `assetUrl`。组件行为由 Playwright 真实后端覆盖，避免 jsdom 中缺少 `URL.createObjectURL` 的脆弱单测。
- E2E：新增 `app/e2e/desktop/story-photo.spec.ts`，共四个用例。① 上传 `e2e/fixtures/photo.png` 断言 `asset-thumb` 的 `complete`、`naturalWidth > 0`、`naturalHeight > 0` 且提示「照片已上传」，确认图片 GET 为 200 且携带 Bearer；`page.reload()` 后再次断言缩略图数量保持、可实际解码、无 `photo-error`，且没有照片相关 console error 或非 favicon 的失败响应；另检查该账号另一本书不显示这张照片。② 拦截图片 GET 返回 503，验证显示 `photo-error`/失败占位、没有成功 toast 和破图 `<img>`，取消拦截刷新后恢复。③ 拦截照片列表 GET 返回 500 后刷新，书标题、已有篇目和文字输入仍可见，仅照片区显示可读错误。④ 用 `URL.createObjectURL/revokeObjectURL` 计数器与延迟的列表响应验证：带照片进入讲述页、列表仍在途时客户端路由返回书架，等旧响应到达后活动对象 URL 数保持 0（RED 时实测为 1）。更新 `full-chain.spec.ts` 增加 `naturalWidth > 0` 与无 `photo-error` 断言，避免原漏测继续存在。
- 视觉 mock 更新后运行桌面/移动视觉回归（如有），并运行完整 `pnpm e2e`。

## 备选与取舍

- 备选：把 `/api/v1/assets/{id}` 改成公开或允许 `?token=`。否决：照片属于私有家庭内容，放开接口破坏现有认证边界；把 JWT 放 URL 会进入浏览历史/日志，不安全。
- 备选：由服务端返回 data URL 或临时签名 URL。否决：需要额外存储/签名机制，hotfix 不值得引入新基础设施；前端 fetch Blob 足够并复用现有 Bearer 认证。
- 多张照片会各自发起一次带认证的 fetch，P1 家庭单书照片数量有限，可接受；未来若需要缩略图压缩/批量接口，可另立 change（不在本次范围）。

## 风险与验证

- 风险：对象 URL 未释放造成内存泄漏 → `onBeforeUnmount` 与重新加载时统一释放；在途异步用 `disposed` + `loadGeneration` 守卫，E2E 验证卸载后不会重建 URL。
- 风险：新增照片列表接口不可用导致整页不可用 → 列表与书/篇目加载解耦，失败仅降级照片区，E2E 覆盖。
- 风险：上传成功但图片加载失败时用户以为什么都没发生 → 明确错误提示且不显示成功 toast；刷新后会按服务端列表重试。
- 风险：修改 `BookView` 影响视觉测试 mock → 更新 `visual.spec.ts` 列表接口返回空数组并跑视觉/全链回归。
- 兼容性：现有照片上传、下载、权限与数据结构不变；只新增 GET 列表与前端取图方式，无迁移。
