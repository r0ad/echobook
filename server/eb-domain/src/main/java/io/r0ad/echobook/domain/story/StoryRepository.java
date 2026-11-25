package io.r0ad.echobook.domain.story;

import java.util.List;
import java.util.Optional;

public interface StoryRepository {

  void save(Story story);

  Optional<Story> findById(String storyId);

  List<Story> findByBookId(String bookId);
}
