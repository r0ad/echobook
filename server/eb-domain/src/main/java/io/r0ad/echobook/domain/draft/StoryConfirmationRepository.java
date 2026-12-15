package io.r0ad.echobook.domain.draft;

import java.util.List;
import java.util.Optional;

/** Append-only storage port for final-copy confirmations. */
public interface StoryConfirmationRepository {

  /** Latest confirmation for one story, or empty when the story has never been confirmed. */
  Optional<StoryConfirmation> findLatestByStory(String storyId);

  /**
   * Latest confirmation for each story of one book, ordered by story id. Stories without a
   * confirmation are omitted; callers merge with the book's story list.
   */
  List<StoryConfirmation> findLatestByBookId(String bookId);

  /**
   * Append one revision. Returns {@code false} only when the unique (story_id, revision) key
   * already exists; every other storage failure propagates.
   */
  boolean appendIfAbsent(StoryConfirmation confirmation);
}
