package io.r0ad.echobook.domain.book;

import java.time.Instant;
import java.util.Objects;

public record BookMember(String bookId, String userId, MemberRole role, Instant createdAt) {

  public BookMember {
    Objects.requireNonNull(bookId, "bookId");
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(role, "role");
    Objects.requireNonNull(createdAt, "createdAt");
  }
}
