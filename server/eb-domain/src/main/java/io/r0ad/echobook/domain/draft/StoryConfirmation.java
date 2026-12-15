package io.r0ad.echobook.domain.draft;

import java.time.Instant;
import java.util.Objects;

/** One append-only confirmation record. A later confirmation gets a larger revision; old rows never change. */
public record StoryConfirmation(
    String id,
    String bookId,
    String storyId,
    int revision,
    FinalSource source,
    String draftId,
    String confirmedBy,
    Instant confirmedAt) {

  public StoryConfirmation {
    requireNonBlank(id, "id");
    requireNonBlank(bookId, "bookId");
    requireNonBlank(storyId, "storyId");
    requireNonBlank(confirmedBy, "confirmedBy");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(confirmedAt, "confirmedAt");
    if (revision < 1) {
      throw new IllegalArgumentException("revision must be >= 1");
    }
    if (source == FinalSource.DRAFT) {
      requireNonBlank(draftId, "draftId");
    } else if (draftId != null) {
      throw new IllegalArgumentException("draftId must be null for ORIGINAL");
    }
  }

  private static void requireNonBlank(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }
}
