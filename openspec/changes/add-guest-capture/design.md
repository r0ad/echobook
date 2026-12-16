# Design

## Context

当前所有讲述接口位于 `/api/v1/books/{bookId}/stories` 并要求 JWT；书的成员关系由 `BookRepository.roleOf(bookId, userId)` 提供。现有 Flyway 最新版本为 V7，Story 保存 `author_id`、`book_id`、内容、状态、字数与时间，没有来源字段。前端使用 Vue Router hash 路由与统一请求封装，路由守卫默认要求登录。

## Data and Domain

- 新增 `GuestCaptureInvite(id, bookId, tokenHash, createdBy, createdAt, expiresAt)` 领域记录和 `GuestCaptureInviteRepository.save/findByTokenHash`。
- Flyway `V16__guest_capture.sql` 新建 `eb_guest_capture_invite`，保存主键、书标识、64 位十六进制令牌摘要、创建者、创建与失效时间；令牌摘要唯一索引，书标识普通索引，不存明文令牌、IP、浏览器标识或访客身份。
- 邀请主键和创建者使用现有 UUID 字符串。邀请有效期固定 30 天（`Duration.ofDays(30)`），由注入的 `Clock` 计算，便于测试过期边界。

## Application and Security

- 新增 `GuestCaptureService`，依赖 `BookRepository`、`GuestCaptureInviteRepository`、`StoryRepository` 与 `Clock`。
- `create(bookId, actorId)` 先查角色：非成员/不存在返回 404，非所有者的成员返回 403；使用 `SecureRandom` 生成 32 字节 Base64URL 无填充令牌，以 SHA-256 十六进制摘要入库，返回 `token/bookId/expiresAt`。
- `resolve(token)` 对 null 或空白令牌也计算摘要并查询，仅接受 `now < expiresAt` 的记录；不可用统一抛 `NOT_FOUND("讲述邀请不存在或已失效")`。返回书标题与失效时间需要书仍存在，否则同样按邀请不可用处理。
- `submit(token, content)` 先解析有效邀请，再按 Story 的 `MIN_CHARS`（20）与 `MAX_CHARS`（5000）校验 `strip()` 后的内容；长度失败分别为 `STORY_TOO_SHORT` 与 `VALIDATION_FAILED("讲述最多 5000 个字")`，与登录讲述一致。创建 `Story` 时 `authorId = invite.id()`，状态 `DRAFT`；来源是邀请 UUID 而非伪造的用户账号，书成员读取不受影响。该标识只写入讲述所属记录，不向匿名访客返回。
- 不修改已有 `StoryService.add` 的成员校验；仅抽取或复用长度校验常量。保存通过 `StoryRepository.save` 在同一请求内完成，邀请解析在写入前。
- 控制器：`POST /api/v1/books/{bookId}/capture-invites`（需登录，201），`GET /api/v1/public/capture-invites/{token}`（公开，书标题+expiresAt），`POST /api/v1/public/capture-invites/{token}/stories`（公开，201，仅返回新讲述 id/wordCount/createdAt 等安全字段，不回传 authorId）。安全配置仅对 `/api/v1/public/capture-invites/**` 放行，生成接口仍受现有鉴权保护；CORS 沿用现有配置。
- 现有书详情响应补充只读 `ownerId`，仅用于前端判断是否展示所有者邀请入口；所有授权判定仍在服务端，成员与非成员不能通过隐藏或展示按钮绕过。

## Frontend

- `app/src/api/client.ts` 增加 `createCaptureInvite(bookId)`、无需 Authorization 的 `getCaptureInvite(token)` 与 `submitGuestStory(token, content)`。公开请求不得自动附加 JWT，也不得在 401 时跳登录。
- `BookView.vue` 仅在所有者视图显示「邀请长辈讲述」入口；生成后展示完整链接（`location.origin + location.pathname + '#/capture/' + token`）与本地失效时间，提供复制按钮及复制失败时的手动选择提示，不持久化明文令牌。
- Router 增加公开 `/capture/:token` 路由，并将其列入免登录白名单；`GuestCaptureView.vue` 使用大字文本域、字数（至少 20、最多 5000）、提交中防重、成功后清空输入并显示「已送达」反馈，允许继续写下一段（清空输入不会隐藏回执，只有再次输入才清除回执）；失效邀请显示统一不可用说明，不提供输入框。
- 沿用现有设计令牌与移动端适配，不引入新依赖。

## Verification and Risks

- TDD：服务单测覆盖令牌生成/哈希不回显、过期边界、非所有者和成员拒绝、统一失效、长度边界、成功保存来源邀请及可重复提交；真实 HTTP 集成覆盖匿名读取与提交、JWT 生成权限、持久化只含摘要及书成员可见新草稿；前端单测覆盖字数、链接与长度反馈辅助函数，Edge E2E 走所有者生成/新匿名页打开/两次提交/成员刷新可见/复制与失效链接。E2E 首轮发现提交成功清空输入会触发监听器把回执立即隐藏，现仅再次输入才清除回执并通过回归。
- 明文令牌仅返回一次，丢失后由所有者重新生成新邀请；本轮不做撤销/列表。30 天有效期内链接可重复提交，属于家庭私密分享链接，不提供公开索引。
- 过期以应用时钟判断；令牌随机性来自 `SecureRandom`，数据库只用于精确摘要查找。网络限流与短信/微信分发不在本轮范围。
