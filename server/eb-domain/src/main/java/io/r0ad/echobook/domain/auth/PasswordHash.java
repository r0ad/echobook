package io.r0ad.echobook.domain.auth;

import java.util.Objects;

/** 密码哈希值对象：只存哈希，永远不持有明文。 */
public record PasswordHash(String value) {

  public PasswordHash {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("password hash must not be blank");
    }
    if (value.length() > 100) {
      throw new IllegalArgumentException("password hash too long");
    }
  }
}
