package io.r0ad.echobook.domain.user;

import java.time.Instant;
import java.util.Objects;

public record User(String id, String email, String displayName, Instant createdAt, String passwordHash) {

  public User {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(displayName, "displayName");
    Objects.requireNonNull(createdAt, "createdAt");
  }

  /** 兼容既有调用：没有密码哈希的账号（旧数据/测试）不可登录。 */
  public User(String id, String email, String displayName, Instant createdAt) {
    this(id, email, displayName, createdAt, null);
  }

  public User withPasswordHash(String hash) {
    return new User(id, email, displayName, createdAt, hash);
  }

  public boolean hasPassword() {
    return passwordHash != null && !passwordHash.isBlank();
  }
}
