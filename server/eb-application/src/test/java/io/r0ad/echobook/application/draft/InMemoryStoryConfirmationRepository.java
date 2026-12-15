package io.r0ad.echobook.application.draft;

import io.r0ad.echobook.domain.draft.StoryConfirmation;
import io.r0ad.echobook.domain.draft.StoryConfirmationRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Insertion-ordered append-only repository used by application tests. */
public class InMemoryStoryConfirmationRepository implements StoryConfirmationRepository {

  private final List<StoryConfirmation> rows = new ArrayList<>();

  @Override
  public Optional<StoryConfirmation> findLatestByStory(String storyId) {
    return rows.stream()
        .filter(row -> row.storyId().equals(storyId))
        .max(Comparator.comparingInt(StoryConfirmation::revision));
  }

  @Override
  public List<StoryConfirmation> findLatestByBookId(String bookId) {
    Map<String, StoryConfirmation> latestByStory = new LinkedHashMap<>();
    for (StoryConfirmation row : rows) {
      if (!row.bookId().equals(bookId)) {
        continue;
      }
      StoryConfirmation current = latestByStory.get(row.storyId());
      if (current == null || row.revision() > current.revision()) {
        latestByStory.put(row.storyId(), row);
      }
    }
    return latestByStory.values().stream()
        .sorted(Comparator.comparing(StoryConfirmation::storyId))
        .toList();
  }

  @Override
  public boolean appendIfAbsent(StoryConfirmation confirmation) {
    boolean revisionTaken =
        rows.stream()
            .anyMatch(
                row ->
                    row.storyId().equals(confirmation.storyId())
                        && row.revision() == confirmation.revision());
    if (revisionTaken) {
      return false;
    }
    rows.add(confirmation);
    return true;
  }

  public List<StoryConfirmation> all() {
    return List.copyOf(rows);
  }
}
