package io.r0ad.echobook.application.render;

import java.util.List;

/** 一本待预览的书：封面信息 + 章节 + 篇目（全部为值对象，不引用领域实体）。 */
public record PreviewBook(
    String title,
    String subtitle,
    String dedication,
    List<PreviewChapter> chapters) {

  public PreviewBook {
    if (title == null || title.isBlank()) {
      throw new IllegalArgumentException("title required");
    }
    chapters = List.copyOf(chapters == null ? List.of() : chapters);
  }
}
