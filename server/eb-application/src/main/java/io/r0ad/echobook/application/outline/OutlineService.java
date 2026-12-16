package io.r0ad.echobook.application.outline;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.outline.GeneratedOutline;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineGenerator;
import io.r0ad.echobook.domain.outline.OutlineGenerationInput;
import io.r0ad.echobook.domain.outline.OutlineNode;
import io.r0ad.echobook.domain.outline.OutlineNodeType;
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
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;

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

  /** 基于最新版创建修订版，不携带基础版本号时仅检查是否为合法修订。 */
  public Outline revise(String userId, String bookId, List<ChapterEdit> edits) {
    return revise(userId, bookId, null, edits);
  }

  /**
   * 基于最新版创建修订版：可改章节标题与顺序，并可重排篇目或把篇目移到其他章。
   * 篇目只能重新分配，不能增删或重复；携带基础版本号时拒绝覆盖更新版本。
   */
  public Outline revise(String userId, String bookId, Integer baseVersion, List<ChapterEdit> edits) {
    books.findById(bookId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    requireMember(bookId, userId);
    Outline base = outlines.findLatest(bookId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "还没有目录"));
    if (baseVersion != null && baseVersion != base.version()) {
      throw new BusinessException(ErrorCode.OUTLINE_VERSION_CONFLICT, "目录已有更新版本，请重新载入");
    }
    if (edits == null || edits.isEmpty()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "章节列表不能为空");
    }
    Set<OutlineTheme> seen = new HashSet<>();
    Map<OutlineTheme, String> titles = new EnumMap<>(OutlineTheme.class);
    for (ChapterEdit edit : edits) {
      if (edit == null || edit.theme() == null || edit.title() == null || edit.title().isBlank()) {
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "章节标题不能为空");
      }
      String title = edit.title().trim();
      if (title.length() > 60) {
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "章节标题最多 60 个字符");
      }
      if (!seen.add(edit.theme())) {
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "章节重复");
      }
      titles.put(edit.theme(), title);
    }
    Set<OutlineTheme> existing = new HashSet<>(base.coveredThemes());
    if (!existing.equals(seen)) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "不能增删章节");
    }

    boolean hasStoryLayout = edits.stream().anyMatch(edit -> edit.storyIds() != null);
    Map<OutlineTheme, List<String>> storyLayout = new EnumMap<>(OutlineTheme.class);
    if (hasStoryLayout) {
      if (edits.stream().anyMatch(edit -> edit.storyIds() == null)) {
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "每章都需要提供篇目顺序");
      }
      Set<String> existingStories = new HashSet<>(base.storyIds());
      Set<String> assignedStories = new HashSet<>();
      for (ChapterEdit edit : edits) {
        for (String storyId : edit.storyIds()) {
          if (storyId == null || storyId.isBlank() || !existingStories.contains(storyId)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "目录中包含不存在的篇目");
          }
          if (!assignedStories.add(storyId)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "同一篇讲述只能出现在一个位置");
          }
        }
        storyLayout.put(edit.theme(), List.copyOf(edit.storyIds()));
      }
      if (!assignedStories.equals(existingStories)) {
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "不能增删篇目");
      }
    }

    Instant now = clock.instant();
    int version = outlines.nextVersion(bookId);
    List<OutlineNode> nodes = new ArrayList<>();
    int chapterOrder = 1;
    for (ChapterEdit edit : edits) {
      OutlineNode original = base.chapters().stream()
          .filter(c -> c.theme() == edit.theme()).findFirst().orElseThrow();
      OutlineNode chapter = new OutlineNode(UUID.randomUUID().toString(), bookId, version,
          OutlineNodeType.CHAPTER, edit.theme(), null, null, chapterOrder++, titles.get(edit.theme()), now);
      nodes.add(chapter);
      int storyOrder = 1;
      List<String> orderedStoryIds = hasStoryLayout
          ? storyLayout.get(edit.theme())
          : base.storiesOf(original.id()).stream().map(OutlineNode::storyId).toList();
      for (String storyId : orderedStoryIds) {
        nodes.add(OutlineNode.story(bookId, version, chapter.id(), storyId, storyOrder++, now));
      }
    }
    Outline outline = new Outline(bookId, version, nodes, now);
    outlines.save(outline);
    return outline;
  }

  public record ChapterEdit(OutlineTheme theme, String title, List<String> storyIds) {

    public ChapterEdit(OutlineTheme theme, String title) {
      this(theme, title, null);
    }
  }

  private void requireMember(String bookId, String userId) {
    if (!books.isMember(bookId, userId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
  }
}
