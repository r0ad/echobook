package io.r0ad.echobook.domain.story;

import java.util.List;
import java.util.Optional;

public interface StoryRepository {

  void save(Story story);

  /** 保存讲述，并记录客户端幂等键；没有幂等键时与普通保存相同。 */
  default void save(Story story, String idempotencyKey) {
    save(story);
  }

  default Optional<Story> findByIdempotencyKey(
      String bookId, String authorId, String idempotencyKey) {
    return Optional.empty();
  }

  Optional<Story> findById(String storyId);

  List<Story> findByBookId(String bookId);
}
