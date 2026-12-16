package io.r0ad.echobook.application.outline;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.outline.GeneratedOutline;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineGenerator;
import io.r0ad.echobook.domain.outline.OutlineGenerationInput;
import io.r0ad.echobook.domain.outline.OutlineNode;
import io.r0ad.echobook.domain.outline.OutlineRepository;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import io.r0ad.echobook.domain.outline.StoryThemeAssignment;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 目录：确定性归类 → 章节草案 → 版本化保存；不修改讲述原文。 */
public class OutlineService {

  private final BookRepository books;
  private final StoryRepository stories;
  private final OutlineRepository outlines;
  private final OutlineGenerator generator;
  private final Clock clock;

  public OutlineService(BookRepository books, StoryRepository stories,
      OutlineRepository outlines, OutlineGenerator generator, Clock clock) {
    this.books = books;
    this.stories = stories;
    this.outlines = outlines;
    this.generator = generator;
    this.clock = clock;
  }

  public Outline generate(String userId, String bookId) {
    var book = books.findById(bookId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    io.r0ad.echobook.application.book.BookAccess.requireWriter(books, bookId, userId);

    List<Story> storyList = stories.findByBookId(bookId).stream()
        .sorted(Comparator.comparing(Story::createdAt).thenComparing(Story::id))
        .toList();
    GeneratedOutline generated = generator.generate(
        new OutlineGenerationInput(bookId, book.title(), storyList));

    Map<String, Story> byId = new LinkedHashMap<>();
    storyList.forEach(s -> byId.put(s.id(), s));
    Map<OutlineTheme, List<String>> byTheme = new EnumMap<>(OutlineTheme.class);
    for (StoryThemeAssignment assignment : generated.assignments()) {
      if (byId.containsKey(assignment.storyId())) {
        byTheme.computeIfAbsent(assignment.theme(), t -> new ArrayList<>())
            .add(assignment.storyId());
      }
    }

    Instant now = clock.instant();
    int version = outlines.nextVersion(bookId);
    List<OutlineNode> nodes = new ArrayList<>();
    int chapterOrder = 1;
    for (OutlineTheme theme : OutlineTheme.ordered()) {
      List<String> ids = byTheme.getOrDefault(theme, List.of());
      if (ids.isEmpty()) {
        continue;
      }
      OutlineNode chapter = OutlineNode.chapter(bookId, version, theme, chapterOrder++, now);
      nodes.add(chapter);
      int storyOrder = 1;
      for (String storyId : ids) {
        nodes.add(OutlineNode.story(bookId, version, chapter.id(), storyId, storyOrder++, now));
      }
    }

    Outline outline = new Outline(bookId, version, nodes, now);
    outlines.save(outline);
    return outline;
  }

  public Outline get(String userId, String bookId, Integer version) {
    books.findById(bookId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    requireMember(bookId, userId);
    if (version == null) {
      return outlines.findLatest(bookId)
          .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "还没有目录"));
    }
    return outlines.find(bookId, version)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "目录版本不存在"));
  }

  private void requireMember(String bookId, String userId) {
    if (!books.isMember(bookId, userId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
  }
}
