package io.r0ad.echobook.domain.memory;

import java.time.Instant;

/** 书籍级记忆；每条都带讲述原文出处，状态只能从 PENDING 向前走。 */
public record Memory(
    String id,
    String bookId,
    String storyId,
    MemoryType type,
    String value,
    String normalizedValue,
    String quote,
    MemoryStatus status,
    Instant createdAt,
    Instant updatedAt) {

  public static final int MAX_VALUE_LENGTH = 200;
  public static final int MAX_QUOTE_LENGTH = 1000;

  public Memory {
    id = requireText(id, "id");
    bookId = requireText(bookId, "bookId");
    storyId = requireText(storyId, "storyId");
    type = requireNonNull(type, "type");
    value = requireText(value, "value");
    normalizedValue = requireText(normalizedValue, "normalizedValue");
    quote = requireText(quote, "quote");
    status = requireNonNull(status, "status");
    createdAt = requireNonNull(createdAt, "createdAt");
    updatedAt = requireNonNull(updatedAt, "updatedAt");
  }

  public static Memory candidate(
      String id,
      String bookId,
      String storyId,
      MemoryType type,
      String value,
      String quote,
      Instant now) {
    return candidate(id, bookId, storyId, type, value, normalizeValue(value), quote, now);
  }

  public static Memory candidate(
      String id,
      String bookId,
      String storyId,
      MemoryType type,
      String value,
      String normalizedValue,
      String quote,
      Instant now) {
    String trimmedValue = requireText(value, "value");
    String trimmedQuote = requireText(quote, "quote");
    if (trimmedValue.length() > MAX_VALUE_LENGTH) {
      throw new IllegalArgumentException("记忆内容最多 " + MAX_VALUE_LENGTH + " 个字符");
    }
    if (trimmedQuote.length() > MAX_QUOTE_LENGTH) {
      throw new IllegalArgumentException("记忆出处最多 " + MAX_QUOTE_LENGTH + " 个字符");
    }
    return new Memory(
        id,
        bookId,
        storyId,
        type,
        trimmedValue,
        requireText(normalizedValue, "normalizedValue"),
        trimmedQuote,
        MemoryStatus.PENDING,
        now,
        now);
  }

  public Memory withStatus(MemoryStatus next, Instant now) {
    return new Memory(
        id, bookId, storyId, type, value, normalizedValue, quote, next, createdAt, now);
  }

  /** 去首尾空白、内部连续空白折叠为一个空格、ASCII 转小写。 */
  public static String normalizeValue(String raw) {
    String trimmed = requireText(raw, "value");
    return trimmed.replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
  }

  private static String requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " 不能为空");
    }
    return value.strip();
  }

  private static <T> T requireNonNull(T value, String field) {
    if (value == null) {
      throw new IllegalArgumentException(field + " 不能为空");
    }
    return value;
  }
}
