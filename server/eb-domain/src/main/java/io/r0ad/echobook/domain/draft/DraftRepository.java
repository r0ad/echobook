package io.r0ad.echobook.domain.draft;

import java.util.List;
import java.util.Optional;

public interface DraftRepository {

  void save(Draft draft, List<DraftParagraph> paragraphs);

  Optional<DraftWithParagraphs> findById(String draftId);

  List<Draft> listByStory(String storyId);

  int nextVersion(String storyId);
}
