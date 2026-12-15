package io.r0ad.echobook.domain.draft;

import java.util.List;
import java.util.Optional;

public interface DraftRepository {

  void save(Draft draft, List<DraftParagraph> paragraphs);

  /**
   * 仅当同一讲述、同一版本空闲时保存整份草稿与段落；已存在时不覆盖任何内容。
   *
   * @return true 表示本次保存成功，false 表示该讲述的该版本已存在
   */
  boolean trySave(Draft draft, List<DraftParagraph> paragraphs);

  Optional<DraftWithParagraphs> findById(String draftId);

  List<Draft> listByStory(String storyId);

  int nextVersion(String storyId);
}
