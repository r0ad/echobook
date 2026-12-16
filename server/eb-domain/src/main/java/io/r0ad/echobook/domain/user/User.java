package io.r0ad.echobook.domain.user;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * 用户身份与账号生命周期。注销申请进入 30 天冷静期，期间仍可通过正确凭据恢复；
 * 到期后的物理清理不由实体负责。
 */
public record User(
    String id,
    String email,
    String displayName,
    Instant createdAt,
    String passwordHash,
    AccountStatus status,
    Instant deletionRequestedAt,
    Instant deletionDueAt) {

  public static final int DELETION_COOLING_OFF_DAYS = 30;

  public User {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(displayName, "displayName");
    Objects.requireNonNull(createdAt, "createdAt");
    status = status == null ? AccountStatus.ACTIVE : status;
    if (status == AccountStatus.PENDING_DELETION
        && (deletionRequestedAt == null || deletionDueAt == null)) {
      throw new IllegalArgumentException("待注销账号必须有申请时间与到期时间");
    }
  }

  /** 兼容既有调用：没有密码哈希的账号（旧数据/测试）不可登录。 */
  public User(String id, String email, String displayName, Instant createdAt) {
    this(id, email, displayName, createdAt, null, AccountStatus.ACTIVE, null, null);
  }

  public User(String id, String email, String displayName, Instant createdAt, String passwordHash) {
    this(id, email, displayName, createdAt, passwordHash, AccountStatus.ACTIVE, null, null);
  }

  public User withPasswordHash(String hash) {
    return new User(
        id, email, displayName, createdAt, hash, status, deletionRequestedAt, deletionDueAt);
  }

  public boolean hasPassword() {
    return passwordHash != null && !passwordHash.isBlank();
  }

  public boolean isActive() {
    return status == AccountStatus.ACTIVE;
  }

  public boolean isPendingDeletion() {
    return status == AccountStatus.PENDING_DELETION;
  }

  public User requestDeletion(Instant now) {
    Objects.requireNonNull(now, "now");
    if (!isActive()) {
      throw new IllegalStateException("只有正常账号可以申请注销");
    }
    return new User(
        id,
        email,
        displayName,
        createdAt,
        passwordHash,
        AccountStatus.PENDING_DELETION,
        now,
        now.plus(DELETION_COOLING_OFF_DAYS, ChronoUnit.DAYS));
  }

  public User restore() {
    if (!isPendingDeletion()) {
      throw new IllegalStateException("只有待注销账号可以恢复");
    }
    return new User(
        id, email, displayName, createdAt, passwordHash, AccountStatus.ACTIVE, null, null);
  }
}
