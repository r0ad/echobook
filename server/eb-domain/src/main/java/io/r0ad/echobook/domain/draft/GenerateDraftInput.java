package io.r0ad.echobook.domain.draft;

import java.util.Objects;

public record GenerateDraftInput(String bookTitle, String storyContent) {

  public GenerateDraftInput {
    bookTitle = bookTitle == null ? "" : bookTitle.strip();
    storyContent = storyContent == null ? "" : storyContent.strip();
    if (storyContent.isEmpty()) {
      throw new IllegalArgumentException("讲述正文不能为空");
    }
  }
}
