package io.r0ad.echobook.domain.book;

import java.time.Instant;

/** 一次性的家庭协作邀请；数据库只保存令牌哈希，不保存明文邀请码。 */
public record BookInvite(
    String id,
    String bookId,
    String tokenHash,
    MemberRole role,
    String createdBy,
    Instant createdAt,
    Instant expiresAt,
    Instant acceptedAt,
    String acceptedBy) {}
