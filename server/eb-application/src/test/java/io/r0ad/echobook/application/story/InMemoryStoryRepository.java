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

  @Override
  public void save(Story story) {
    stories.put(story.id(), story);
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
