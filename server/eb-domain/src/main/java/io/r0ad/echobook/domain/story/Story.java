package io.r0ad.echobook.domain.story;

import java.time.Instant;
import java.util.Objects;

public record Story(
    String id,
    String bookId,
    String authorId,
    String content,
    StoryStatus status,
    int wordCount,
    Instant createdAt,
    Instant updatedAt) {

  public static final int MIN_CHARS = 20;
  public static final int MAX_CHARS = 5000;

  public Story {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(bookId, "bookId");
    Objects.requireNonNull(authorId, "authorId");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
    content = content == null ? "" : content.strip();
    int length = content.length();
    if (length < MIN_CHARS) {
      throw new IllegalArgumentException("讲述至少写 20 个字");
    }
    if (length > MAX_CHARS) {
      throw new IllegalArgumentException("讲述最多 5000 个字");
    }
    if (wordCount != length) {
      throw new IllegalArgumentException("wordCount 必须等于正文字符数");
    }
  }
}
