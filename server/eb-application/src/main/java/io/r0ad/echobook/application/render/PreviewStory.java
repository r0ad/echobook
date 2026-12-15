package io.r0ad.echobook.application.render;

import java.util.List;

/** 预览中的一篇：标题、按序段落与照片数（照片本轮只参与排版留白）。 */
public record PreviewStory(String title, List<String> paragraphs, int photoCount) {

  public PreviewStory {
    if (title == null || title.isBlank()) {
      throw new IllegalArgumentException("title required");
    }
    if (paragraphs == null || paragraphs.isEmpty()) {
      throw new IllegalArgumentException("paragraphs required");
    }
    for (String paragraph : paragraphs) {
      if (paragraph == null || paragraph.isBlank()) {
        throw new IllegalArgumentException("paragraph must not be blank");
      }
    }
    if (photoCount < 0) {
      throw new IllegalArgumentException("photoCount must be >= 0");
    }
    paragraphs = List.copyOf(paragraphs);
  }
}
