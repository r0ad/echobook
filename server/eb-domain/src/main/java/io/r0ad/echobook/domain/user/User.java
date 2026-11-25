package io.r0ad.echobook.domain.user;

import java.time.Instant;
import java.util.Objects;

public record User(String id, String email, String displayName, Instant createdAt) {

  public User {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(displayName, "displayName");
    Objects.requireNonNull(createdAt, "createdAt");
  }
}
