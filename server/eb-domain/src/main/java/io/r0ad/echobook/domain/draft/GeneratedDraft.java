package io.r0ad.echobook.domain.draft;

import java.util.List;
import java.util.Objects;

public record GeneratedDraft(String title, List<GeneratedParagraph> paragraphs) {

  public GeneratedDraft {
    title = title == null ? "" : title.strip();
    if (title.isEmpty()) {
      throw new IllegalArgumentException("生成标题不能为空");
    }
    paragraphs = paragraphs == null ? List.of() : List.copyOf(paragraphs);
    if (paragraphs.isEmpty()) {
      throw new IllegalArgumentException("生成成稿至少一段");
    }
  }
}
