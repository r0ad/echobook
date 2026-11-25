package io.r0ad.echobook.application.memory;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.memory.CandidateMemory;
import io.r0ad.echobook.domain.memory.ExtractionInput;
import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryExtractor;
import io.r0ad.echobook.domain.memory.MemoryRepository;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public class MemoryService {

  private static final List<MemoryStatus> DEFAULT_STATUSES =
      List.of(MemoryStatus.PENDING, MemoryStatus.CONFIRMED);

  private final BookService books;
  private final StoryRepository stories;
  private final MemoryRepository memories;
  private final MemoryExtractor extractor;
  private final Clock clock;

  public MemoryService(
      BookService books,
      StoryRepository stories,
      MemoryRepository memories,
      MemoryExtractor extractor,
      Clock clock) {
    this.books = books;
    this.stories = stories;
    this.memories = memories;
    this.extractor = extractor;
    this.clock = clock;
  }

  public List<Memory> extract(String userId, String storyId) {
    Story story = stories.findById(storyId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在"));
    books.requireMember(story.bookId(), userId);

    List<CandidateMemory> candidates =
        extractor.extract(new ExtractionInput("", story.content()));
    Instant now = clock.instant();
    for (CandidateMemory candidate : candidates) {
      if (!story.content().contains(candidate.quote())) {
        continue;
      }
      if (memories.findBySource(storyId, candidate.type(), candidate.normalizedValue())
          .isPresent()) {
        continue;
      }
      memories.save(Memory.candidate(
          UUID.randomUUID().toString(),
          story.bookId(),
          storyId,
          candidate.type(),
          candidate.value(),
          candidate.quote(),
          now));
    }
    return memories.listByStory(storyId);
  }

  public List<Memory> list(String userId, String bookId, Collection<MemoryStatus> statuses) {
    books.requireMember(bookId, userId);
    Collection<MemoryStatus> effective =
        statuses == null || statuses.isEmpty() ? DEFAULT_STATUSES : statuses;
    return memories.listByBook(bookId, effective);
  }

  public Memory confirm(String userId, String memoryId) {
    return transition(userId, memoryId, MemoryStatus.CONFIRMED);
  }

  public Memory dismiss(String userId, String memoryId) {
    return transition(userId, memoryId, MemoryStatus.DISMISSED);
  }

  private Memory transition(String userId, String memoryId, MemoryStatus target) {
    Memory memory = memories.findById(memoryId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "记忆不存在"));
    books.requireMember(memory.bookId(), userId);
    if (memory.status() == target) {
      return memory;
    }
    // 用户可以改变主意：已确认可撤回为忽略，已忽略也可再确认；但不会回到待确认。
    return memories.save(memory.withStatus(target, clock.instant()));
  }
}
