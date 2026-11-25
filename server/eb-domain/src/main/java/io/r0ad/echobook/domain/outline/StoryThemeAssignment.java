package io.r0ad.echobook.domain.outline;

public record StoryThemeAssignment(String storyId, OutlineTheme theme) {
  public StoryThemeAssignment {
    if (storyId == null || storyId.isBlank()) {
      throw new IllegalArgumentException("storyId required");
    }
    if (theme == null || theme == OutlineTheme.UNSORTED) {
      throw new IllegalArgumentException("ordered theme required");
    }
  }
}
