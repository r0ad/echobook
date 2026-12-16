package io.r0ad.echobook.application.story;

import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryStoryRepository implements StoryRepository {

  private final Map<String, Story> stories = new LinkedHashMap<>();
  private final Map<String, Story> byKey = new LinkedHashMap<>();

  @Override
  public void save(Story story) {
    stories.put(story.id(), story);
  }

  @Override
  public void save(Story story, String idempotencyKey) {
    save(story);
    if (idempotencyKey != null) {
      byKey.put(story.bookId() + "|" + story.authorId() + "|" + idempotencyKey, story);
    }
  }

  @Override
  public Optional<Story> findByIdempotencyKey(
      String bookId, String authorId, String idempotencyKey) {
    return Optional.ofNullable(byKey.get(bookId + "|" + authorId + "|" + idempotencyKey));
  }

  @Override
  public Optional<Story> findById(String storyId) {
    return Optional.ofNullable(stories.get(storyId));
  }

  @Override
  public List<Story> findByBookId(String bookId) {
    return new ArrayList<>(
        stories.values().stream().filter(s -> s.bookId().equals(bookId)).toList());
  }
}
