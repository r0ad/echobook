package io.r0ad.echobook.domain.share;

import java.time.Instant;

/** 只读分享链接；数据库仅保存令牌哈希，不保存可直接访问的明文令牌。 */
public record ShareLink(
    String id,
    String bookId,
    String draftId,
    String tokenHash,
    Instant createdAt,
    Instant expiresAt) {}
