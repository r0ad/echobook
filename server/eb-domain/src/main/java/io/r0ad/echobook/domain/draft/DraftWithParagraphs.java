package io.r0ad.echobook.domain.draft;

import java.util.List;

public record DraftWithParagraphs(Draft draft, List<DraftParagraph> paragraphs) {

  public DraftWithParagraphs {
    paragraphs = paragraphs == null ? List.of() : List.copyOf(paragraphs);
  }

  /** 当前版本仍需作者逐条处置的事实数（PENDING）。 */
  public int pendingFacts() {
    return (int)
        paragraphs.stream()
            .flatMap(paragraph -> paragraph.facts().stream())
            .filter(fact -> fact.resolution() == FactResolution.PENDING)
            .count();
  }

  public int checkedFacts() {
    int total =
        (int) paragraphs.stream().flatMap(paragraph -> paragraph.facts().stream()).count();
    return total - pendingFacts();
  }
}
