package io.r0ad.echobook.domain.book;

import java.time.Instant;
import java.util.Objects;

public record Book(
    String id,
    String title,
    String subtitle,
    String dedication,
    String ownerId,
    BookStatus status,
    Instant createdAt,
    Instant updatedAt) {

  public static final int MAX_TITLE_LENGTH = 80;

  public Book {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(ownerId, "ownerId");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
    title = title == null ? "" : title.strip();
    if (title.isEmpty() || title.length() > MAX_TITLE_LENGTH) {
      throw new IllegalArgumentException("标题需为 1–80 个字符");
    }
    subtitle = normalize(subtitle);
    dedication = normalize(dedication);
    if (subtitle != null && subtitle.length() > 120) {
      throw new IllegalArgumentException("副标题最多 120 个字符");
    }
    if (dedication != null && dedication.length() > 300) {
      throw new IllegalArgumentException("献词最多 300 个字符");
    }
  }

  private static String normalize(String value) {
    if (value == null) {
      return null;
    }
    String stripped = value.strip();
    return stripped.isEmpty() ? null : stripped;
  }
}
