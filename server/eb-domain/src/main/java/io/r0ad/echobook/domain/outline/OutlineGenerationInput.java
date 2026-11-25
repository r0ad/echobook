package io.r0ad.echobook.domain.outline;

import io.r0ad.echobook.domain.story.Story;
import java.util.List;

public record OutlineGenerationInput(String bookId, String bookTitle, List<Story> stories) {
  public OutlineGenerationInput {
    if (bookId == null || bookId.isBlank()) {
      throw new IllegalArgumentException("bookId required");
    }
    stories = List.copyOf(stories == null ? List.of() : stories);
  }
}
