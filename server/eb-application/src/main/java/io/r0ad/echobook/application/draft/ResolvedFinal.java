package io.r0ad.echobook.application.draft;

import io.r0ad.echobook.domain.draft.FinalSource;
import java.util.List;
import java.util.Objects;

/** Immutable title and paragraphs resolved from a story's effective final choice. */
public record ResolvedFinal(
    String title,
    List<String> paragraphs,
    boolean confirmed,
    FinalSource source,
    String draftId,
    Integer draftVersion,
    int revision) {

  public ResolvedFinal {
    paragraphs = List.copyOf(Objects.requireNonNull(paragraphs, "paragraphs"));
  }
}
