package io.r0ad.echobook.domain.outline;

import java.time.Instant;
import java.util.UUID;

/** 目录节点：章节（type=CHAPTER）或章内篇目（type=STORY）。 */
public record OutlineNode(
    String id,
    String bookId,
    int version,
    OutlineNodeType type,
    OutlineTheme theme,
    String parentId,
    String storyId,
    int orderNo,
    String title,
    Instant createdAt) {

  public OutlineNode {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("id required");
    }
    if (bookId == null || bookId.isBlank()) {
      throw new IllegalArgumentException("bookId required");
    }
    if (version < 1) {
      throw new IllegalArgumentException("version must be >= 1");
    }
    if (type == null) {
      throw new IllegalArgumentException("type required");
    }
    if (orderNo < 1) {
      throw new IllegalArgumentException("orderNo must be >= 1");
    }
    if (createdAt == null) {
      throw new IllegalArgumentException("createdAt required");
    }
    switch (type) {
      case CHAPTER -> {
        if (theme == null || theme == OutlineTheme.UNSORTED) {
          throw new IllegalArgumentException("chapter requires an ordered theme");
        }
        if (parentId != null) {
          throw new IllegalArgumentException("chapter must not have parent");
        }
        if (storyId != null) {
          throw new IllegalArgumentException("chapter must not reference a story");
        }
        if (title == null || title.isBlank()) {
          throw new IllegalArgumentException("chapter title required");
        }
      }
      case STORY -> {
        if (parentId == null || parentId.isBlank()) {
          throw new IllegalArgumentException("story requires chapter parent");
        }
        if (storyId == null || storyId.isBlank()) {
          throw new IllegalArgumentException("story requires storyId");
        }
        if (theme != null) {
          throw new IllegalArgumentException("story node must not carry a theme");
        }
      }
    }
  }

  public static OutlineNode chapter(
      String bookId, int version, OutlineTheme theme, int orderNo, Instant now) {
    return new OutlineNode(UUID.randomUUID().toString(), bookId, version, OutlineNodeType.CHAPTER,
        theme, null, null, orderNo, theme.label(), now);
  }

  public static OutlineNode story(
      String bookId, int version, String chapterId, String storyId, int orderNo, Instant now) {
    return new OutlineNode(UUID.randomUUID().toString(), bookId, version, OutlineNodeType.STORY,
        null, chapterId, storyId, orderNo, null, now);
  }
}
