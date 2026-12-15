package io.r0ad.echobook.application.draft;

import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftRepository;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryDraftRepository implements DraftRepository {

  private final Map<String, DraftWithParagraphs> drafts = new LinkedHashMap<>();

  @Override
  public void save(Draft draft, List<DraftParagraph> paragraphs) {
    drafts.put(draft.id(), new DraftWithParagraphs(draft, paragraphs));
  }

  @Override
  public boolean trySave(Draft draft, List<DraftParagraph> paragraphs) {
    boolean versionTaken =
        drafts.values().stream()
            .map(DraftWithParagraphs::draft)
            .anyMatch(
                existing ->
                    existing.storyId().equals(draft.storyId())
                        && existing.version() == draft.version());
    if (versionTaken || drafts.containsKey(draft.id())) {
      return false;
    }
    drafts.put(draft.id(), new DraftWithParagraphs(draft, paragraphs));
    return true;
  }

  @Override
  public Optional<DraftWithParagraphs> findById(String draftId) {
    return Optional.ofNullable(drafts.get(draftId));
  }

  @Override
  public List<Draft> listByStory(String storyId) {
    return new ArrayList<>(
        drafts.values().stream()
            .map(DraftWithParagraphs::draft)
            .filter(draft -> draft.storyId().equals(storyId))
            .sorted((a, b) -> Integer.compare(b.version(), a.version()))
            .toList());
  }

  @Override
  public int nextVersion(String storyId) {
    return drafts.values().stream()
            .map(DraftWithParagraphs::draft)
            .filter(draft -> draft.storyId().equals(storyId))
            .mapToInt(Draft::version)
            .max()
            .orElse(0)
        + 1;
  }
}
