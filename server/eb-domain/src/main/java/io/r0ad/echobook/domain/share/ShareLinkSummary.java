package io.r0ad.echobook.domain.share;

import java.time.Instant;

/** 分享管理列表项；不含令牌或令牌哈希，页面不再展示已生成的链接。 */
public record ShareLinkSummary(
    String id, String draftId, String draftTitle,
    Instant createdAt, Instant expiresAt, Instant revokedAt) {}
