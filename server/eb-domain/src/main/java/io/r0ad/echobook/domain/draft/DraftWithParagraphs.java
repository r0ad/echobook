package io.r0ad.echobook.domain.draft;

import java.util.List;

public record DraftWithParagraphs(Draft draft, List<DraftParagraph> paragraphs) {

  public DraftWithParagraphs {
    paragraphs = paragraphs == null ? List.of() : List.copyOf(paragraphs);
  }
}
