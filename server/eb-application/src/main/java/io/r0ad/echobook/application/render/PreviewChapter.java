package io.r0ad.echobook.application.render;

import java.util.List;

/** 预览中的一章：主题标签 + 章标题 + 篇目。 */
public record PreviewChapter(String themeLabel, String title, List<PreviewStory> stories) {

  public PreviewChapter {
    if (themeLabel == null || themeLabel.isBlank()) {
      throw new IllegalArgumentException("themeLabel required");
    }
    if (title == null || title.isBlank()) {
      throw new IllegalArgumentException("title required");
    }
    stories = List.copyOf(stories == null ? List.of() : stories);
  }
}
