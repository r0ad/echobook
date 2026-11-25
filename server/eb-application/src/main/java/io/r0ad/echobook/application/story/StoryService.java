package io.r0ad.echobook.application.story;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class StoryService {

  private final StoryRepository stories;
  private final BookService books;
  private final Clock clock;

  public StoryService(StoryRepository stories, BookService books, Clock clock) {
    this.stories = stories;
    this.books = books;
    this.clock = clock;
  }

  public Story add(String bookId, String userId, String content, StoryStatus status) {
    books.requireMember(bookId, userId);
    String stripped = content == null ? "" : content.strip();
    int length = stripped.length();
    if (length < Story.MIN_CHARS) {
      throw new BusinessException(ErrorCode.STORY_TOO_SHORT);
    }
    if (length > Story.MAX_CHARS) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "讲述最多 5000 个字");
    }
    Instant now = clock.instant();
    Story story;
    try {
      story = new Story(
          UUID.randomUUID().toString(), bookId, userId, stripped, status, length, now, now);
    } catch (IllegalArgumentException e) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, e.getMessage());
    }
    stories.save(story);
    return story;
  }

  public List<Story> list(String bookId, String userId) {
    books.requireMember(bookId, userId);
    return stories.findByBookId(bookId);
  }
}
