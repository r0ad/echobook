# Design

## Context

请先阅读 proposal.md。现有 `eb_guest_capture_invite` 保存邀请摘要、书、创建者、创建与失效时间；公开资源只按令牌摘要查询并判断 `now < expiresAt`。上一变更已为书详情提供 `ownerId` 和前端所有者邀请卡片，本轮在其上补充生命周期管理。

## Goals / Non-Goals

**Goals:** 所有者查看和管理当前有效邀请；撤销立即使公开读取和提交失效；跨书与角色隔离；不增加明文令牌暴露。

**Non-Goals:** 不显示历史撤销记录或审计流水，不恢复已撤销邀请，不重新显示已丢失明文的旧链接，不引入邮件/短信分发。

## Decisions

1. 迁移 V9 为邀请表增加 `revoked_at TIMESTAMP NULL`。撤销写入撤销时刻并保留行，不物理删去邀请；旧数据默认为未撤销。
2. 仓储增加 `findActiveByBookId(bookId, now)`（同书、`revoked_at IS NULL`、`expires_at > now`，按创建时间倒序）与 `revoke(id, bookId, now)`（仅更新属于该书、未撤销且未过期的行，返回是否命中）。公开摘要查找同时要求 `revoked_at IS NULL`，保证读取、提交与重复撤销使用同一失效口径。
3. 领域邀请视图新增只读的 `GuestCaptureInviteSummary(id, createdAt, expiresAt)`；不复用包含摘要的领域记录作为 HTTP 响应，避免摘要被序列化。
4. 管理 API 仍位于 `/api/v1/books/{bookId}/capture-invites`：`GET` 返回 `{items:[...]}`；`DELETE /{inviteId}` 成功 204，无可撤销邀请 404。服务先用 `roleOf` 做权限：非成员/不存在 404 `EB-40401`，成员但非所有者 403 `EB-40301`；之后才检查邀请归属与状态，避免跨书撤销。
5. 前端 `api.ts` 增加 `listCaptureInvites`、`revokeCaptureInvite`，打开书页时仅所有者加载有效列表；生成成功后刷新。撤销前用 `window.confirm` 明确提示「撤销后这个链接将立刻失效，已经收到的讲述不会删除」，确认后调用 API 并把该邀请从列表移除；失败保留列表并提示。列表只显示本地时间与剩余有效状态，不显示或复制旧令牌。

## Risks / Trade-offs

- [数据库已有行] → `ADD COLUMN` 可空默认 null，旧邀请继续按原逻辑有效；H2/MySQL 均支持。
- [撤销与并发提交竞态] → 提交先按有效摘要解析，再保存讲述；极窄窗口内已解析的提交可能完成，但后续请求必定不可用。不以分布式锁扩大范围，设计如实记录此边界。
- [过期未清理的行] → 列表与撤销均过滤过期邀请，保留行供审计基础数据，不影响安全。
- [所有者刷新后无法复制旧链接] → 明文不由服务端保留，继续通过重新生成新邀请获得可用链接；界面明确说明。
