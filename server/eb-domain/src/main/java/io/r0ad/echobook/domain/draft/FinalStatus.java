package io.r0ad.echobook.domain.draft;

import java.time.Instant;

/**
 * Effective final-copy state for one story.
 *
 * <p>{@code confirmed} means the choice can currently be used for preview. A DRAFT choice whose
 * draft is missing or empty is represented as {@code confirmed=false, source=DRAFT,
 * draftId=<original>, draftVersion=null} while keeping the original revision and confirmation
 * metadata for display.
 */
public record FinalStatus(
    String storyId,
    boolean confirmed,
    FinalSource source,
    String draftId,
    Integer draftVersion,
    int revision,
    String confirmedBy,
    Instant confirmedAt) {

  public FinalStatus {
    if (storyId == null || storyId.isBlank()) {
      throw new IllegalArgumentException("storyId must not be blank");
    }
    if (confirmed) {
      requireConfirmed(source, draftId, draftVersion, revision, confirmedBy, confirmedAt);
    } else {
      requireUnconfirmed(source, draftId, draftVersion, revision, confirmedBy, confirmedAt);
    }
  }

  public static FinalStatus unconfirmed(String storyId) {
    return new FinalStatus(storyId, false, null, null, null, 0, null, null);
  }

  public static FinalStatus unavailableDraft(
      String storyId, String draftId, StoryConfirmation latest) {
    return new FinalStatus(
        storyId,
        false,
        FinalSource.DRAFT,
        draftId,
        null,
        latest.revision(),
        latest.confirmedBy(),
        latest.confirmedAt());
  }

  private static void requireConfirmed(
      FinalSource source,
      String draftId,
      Integer draftVersion,
      int revision,
      String confirmedBy,
      Instant confirmedAt) {
    if (source == null || revision < 1) {
      throw new IllegalArgumentException("confirmed status needs a source and revision >= 1");
    }
    if (confirmedBy == null || confirmedBy.isBlank() || confirmedAt == null) {
      throw new IllegalArgumentException("confirmed status needs confirmedBy and confirmedAt");
    }
    if (source == FinalSource.ORIGINAL) {
      if (draftId != null || draftVersion != null) {
        throw new IllegalArgumentException("ORIGINAL status must not carry draft fields");
      }
      return;
    }
    if (draftId == null || draftId.isBlank()) {
      throw new IllegalArgumentException("DRAFT status needs draftId");
    }
    if (draftVersion == null || draftVersion < 1) {
      throw new IllegalArgumentException("confirmed DRAFT status needs draftVersion >= 1");
    }
  }

  private static void requireUnconfirmed(
      FinalSource source,
      String draftId,
      Integer draftVersion,
      int revision,
      String confirmedBy,
      Instant confirmedAt) {
    if (draftVersion != null) {
      throw new IllegalArgumentException("unconfirmed status must not carry draftVersion");
    }
    if (source == null) {
      if (draftId != null
          || revision != 0
          || confirmedBy != null
          || confirmedAt != null) {
        throw new IllegalArgumentException("unselected status must be empty");
      }
      return;
    }
    if (source == FinalSource.DRAFT) {
      if (draftId == null
          || draftId.isBlank()
          || revision < 1
          || confirmedBy == null
          || confirmedBy.isBlank()
          || confirmedAt == null) {
        throw new IllegalArgumentException("unavailable DRAFT status must keep its earlier confirmation");
      }
      return;
    }
    throw new IllegalArgumentException("ORIGINAL selection is always a confirmed status");
  }
}
