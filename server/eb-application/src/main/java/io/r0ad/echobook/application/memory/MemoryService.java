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
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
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
    books.requireWriter(story.bookId(), userId);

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
          candidate.normalizedValue(),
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

  /** 找出共享同一归一化槽位（类型 + normalizedValue）却给出了不同内容的记忆。 */
  public List<ConflictGroup> conflicts(String userId, String bookId) {
    books.requireMember(bookId, userId);
    Map<String, List<Memory>> slots = new LinkedHashMap<>();
    for (Memory memory : memories.listByBook(bookId, List.of(MemoryStatus.PENDING, MemoryStatus.CONFIRMED))) {
      String key = memory.type().name() + "|" + memory.normalizedValue();
      slots.computeIfAbsent(key, k -> new ArrayList<>()).add(memory);
    }
    List<ConflictGroup> groups = new ArrayList<>();
    for (List<Memory> slot : slots.values()) {
      long distinct = slot.stream().map(Memory::value).distinct().count();
      if (distinct > 1) {
        groups.add(new ConflictGroup(slot.get(0).type().name(), slot.get(0).normalizedValue(), List.copyOf(slot)));
      }
    }
    return groups;
  }

  /** 人工裁决：保留指定记忆为已确认，同一槽位中内容不同的其他记忆标记为已忽略。 */
  public Memory resolveConflict(String userId, String memoryId) {
    Memory winner = memories.findById(memoryId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "记忆不存在"));
    books.requireWriter(winner.bookId(), userId);
    Instant now = clock.instant();
    for (Memory other : memories.listByBook(winner.bookId(), List.of(MemoryStatus.PENDING, MemoryStatus.CONFIRMED))) {
      if (!other.id().equals(winner.id())
          && other.type() == winner.type()
          && other.normalizedValue().equals(winner.normalizedValue())
          && !other.value().equals(winner.value())) {
        memories.save(other.withStatus(MemoryStatus.DISMISSED, now));
      }
    }
    return memories.save(winner.withStatus(MemoryStatus.CONFIRMED, now));
  }

  public record ConflictGroup(String type, String normalizedValue, List<Memory> memories) {}

  private Memory transition(String userId, String memoryId, MemoryStatus target) {
    Memory memory = memories.findById(memoryId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "记忆不存在"));
    books.requireWriter(memory.bookId(), userId);
    if (memory.status() == target) {
      return memory;
    }
    // 用户可以改变主意：已确认可撤回为忽略，已忽略也可再确认；但不会回到待确认。
    return memories.save(memory.withStatus(target, clock.instant()));
  }
}
