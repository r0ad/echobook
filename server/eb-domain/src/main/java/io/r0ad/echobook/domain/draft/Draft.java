package io.r0ad.echobook.domain.draft;

import java.time.Instant;
import java.util.Objects;

/**
 * 一段讲述生成的一版成稿（不含段落）。版本按 story 递增，旧版不覆盖。
 */
public record Draft(
    String id,
    String bookId,
    String storyId,
    int version,
    String title,
    DraftStatus status,
    String generatedBy,
    Instant createdAt) {

  public static final int MAX_TITLE_LENGTH = 80;

  public Draft {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(bookId, "bookId");
    Objects.requireNonNull(storyId, "storyId");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(generatedBy, "generatedBy");
    Objects.requireNonNull(createdAt, "createdAt");
    title = title == null ? "" : title.strip();
    if (title.isEmpty()) {
      throw new IllegalArgumentException("成稿标题不能为空");
    }
    if (title.length() > MAX_TITLE_LENGTH) {
      throw new IllegalArgumentException("成稿标题最多 " + MAX_TITLE_LENGTH + " 个字");
    }
    if (version < 1) {
      throw new IllegalArgumentException("版本号从 1 开始");
    }
  }
}
