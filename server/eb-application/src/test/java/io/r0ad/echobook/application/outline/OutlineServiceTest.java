package io.r0ad.echobook.application.outline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.InMemoryBookRepository;
import io.r0ad.echobook.application.story.InMemoryStoryRepository;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineRepository;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OutlineServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-25T04:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private InMemoryBookRepository books;
  private InMemoryStoryRepository stories;
  private InMemoryOutlineRepository outlines;
  private OutlineService service;
  private Book book;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    stories = new InMemoryStoryRepository();
    outlines = new InMemoryOutlineRepository();
    service = new OutlineService(books, stories, outlines,
        new KeywordOutlineThemeClassifier(), CLOCK);
    book = books.seed("我的一生", "u1");
  }

  @Test
  void generateGroupsStoriesByTheme() {
    story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    story("进厂当了工人，跟着师傅学车床，一干就是十年。");
    story("今天天气不错，出门走了走，心情也好了不少。");

    Outline outline = service.generate("u1", book.id());

    assertThat(outline.version()).isEqualTo(1);
    assertThat(outline.chapters()).extracting(n -> n.theme().label())
        .containsExactly("童年", "职业");
    assertThat(outline.storyIds()).hasSize(2);
    assertThat(outline.gaps()).hasSize(10).doesNotContain(OutlineTheme.CHILDHOOD, OutlineTheme.CAREER);
  }

  @Test
  void secondGenerationIncrementsVersionAndKeepsOldOne() {
    story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");

    service.generate("u1", book.id());
    Outline second = service.generate("u1", book.id());

    assertThat(second.version()).isEqualTo(2);
    assertThat(outlines.find(book.id(), 1)).isPresent();
    assertThat(outlines.find(book.id(), 1).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  void nonMemberCannotGenerate() {
    assertThatThrownBy(() -> service.generate("u2", book.id()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void unknownBookIsNotFound() {
    assertThatThrownBy(() -> service.generate("u1", "missing"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void emptyBookProducesEmptyOutlineAndAllGaps() {
    Outline outline = service.generate("u1", book.id());

    assertThat(outline.chapters()).isEmpty();
    assertThat(outline.gaps()).hasSize(12);
  }

  @Test
  void getReturnsLatestOrSpecificVersion() {
    story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    service.generate("u1", book.id());
    service.generate("u1", book.id());

    assertThat(service.get("u1", book.id(), null).version()).isEqualTo(2);
    assertThat(service.get("u1", book.id(), 1).version()).isEqualTo(1);
  }

  @Test
  void getWithoutOutlineIsNotFound() {
    assertThatThrownBy(() -> service.get("u1", book.id(), null))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void reviseCreatesNewVersionWithRenamedAndReorderedChapters() {
    Story child = story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    story("进厂当了工人，跟着师傅学车床，一干就是十年。");
    Outline first = service.generate("u1", book.id());

    Outline revised = service.revise("u1", book.id(), List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CAREER, "我的工厂岁月"),
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "田埂上的童年")));

    assertThat(revised.version()).isEqualTo(2);
    assertThat(revised.chapters()).extracting(n -> n.theme())
        .containsExactly(OutlineTheme.CAREER, OutlineTheme.CHILDHOOD);
    assertThat(revised.chapters()).extracting(n -> n.title())
        .containsExactly("我的工厂岁月", "田埂上的童年");
    assertThat(revised.storyIds()).contains(child.id());
    assertThat(revised.storyIds()).hasSize(2);
    assertThat(outlines.find(book.id(), 1).orElseThrow().chapters().get(0).title())
        .isNotEqualTo("我的工厂岁月");
  }

  @Test
  void reviseRejectsMissingChapter() {
    story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    service.generate("u1", book.id());

    assertThatThrownBy(() -> service.revise("u1", book.id(), List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CAREER, "不存在"))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void reviseMovesStoriesAcrossChaptersAndReordersWithinThem() {
    Story firstChildhood = story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    Story secondChildhood = story("小时候，我和姐姐在村口的小河边捉鱼，总舍不得回家。");
    Story career = story("进厂当了工人，跟着师傅学车床，一干就是十年。");
    Outline first = service.generate("u1", book.id());
    List<String> originalChildhoodOrder = first.storiesOf(first.chapters().get(0).id()).stream()
        .map(n -> n.storyId()).toList();
    List<String> originalCareerOrder = first.storiesOf(first.chapters().get(1).id()).stream()
        .map(n -> n.storyId()).toList();

    Outline revised = service.revise("u1", book.id(), 1, List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CAREER, "我的工厂岁月",
            List.of(secondChildhood.id(), career.id())),
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "田埂上的童年",
            List.of(firstChildhood.id()))));

    assertThat(revised.version()).isEqualTo(2);
    assertThat(revised.chapters()).extracting(n -> n.theme())
        .containsExactly(OutlineTheme.CAREER, OutlineTheme.CHILDHOOD);
    assertThat(revised.storiesOf(revised.chapters().get(0).id()))
        .extracting(n -> n.storyId())
        .containsExactly(secondChildhood.id(), career.id());
    assertThat(revised.storiesOf(revised.chapters().get(1).id()))
        .extracting(n -> n.storyId())
        .containsExactly(firstChildhood.id());
    assertThat(revised.storyIds())
        .containsExactlyInAnyOrder(firstChildhood.id(), secondChildhood.id(), career.id());

    Outline old = outlines.find(book.id(), first.version()).orElseThrow();
    assertThat(old.storiesOf(old.chapters().get(0).id()))
        .extracting(n -> n.storyId())
        .containsExactlyElementsOf(originalChildhoodOrder);
    assertThat(old.storiesOf(old.chapters().get(1).id()))
        .extracting(n -> n.storyId())
        .containsExactlyElementsOf(originalCareerOrder);
  }

  @Test
  void reviseAllowsAChapterToBecomeEmptyWhenAllStoriesMoveAway() {
    Story childhood = story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    Story career = story("进厂当了工人，跟着师傅学车床，一干就是十年。");
    service.generate("u1", book.id());

    Outline revised = service.revise("u1", book.id(), 1, List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "童年", List.of(childhood.id(), career.id())),
        new OutlineService.ChapterEdit(OutlineTheme.CAREER, "职业", List.of())));

    assertThat(revised.chapters()).hasSize(2);
    assertThat(revised.storiesOf(revised.chapters().get(0).id()))
        .extracting(n -> n.storyId())
        .containsExactly(childhood.id(), career.id());
    assertThat(revised.storiesOf(revised.chapters().get(1).id())).isEmpty();
    assertThat(revised.storyIds()).hasSize(2);
  }

  @Test
  void reviseRejectsDuplicateStoryAcrossChapters() {
    Story childhood = story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    story("进厂当了工人，跟着师傅学车床，一干就是十年。");
    service.generate("u1", book.id());

    assertThatThrownBy(() -> service.revise("u1", book.id(), 1, List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "童年", List.of(childhood.id())),
        new OutlineService.ChapterEdit(OutlineTheme.CAREER, "职业", List.of(childhood.id())))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(outlines.findLatest(book.id()).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  void reviseRejectsUnknownStory() {
    story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    story("进厂当了工人，跟着师傅学车床，一干就是十年。");
    service.generate("u1", book.id());

    assertThatThrownBy(() -> service.revise("u1", book.id(), 1, List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "童年", List.of("not-in-outline")),
        new OutlineService.ChapterEdit(OutlineTheme.CAREER, "职业", List.of()))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(outlines.findLatest(book.id()).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  void reviseRejectsLayoutThatOmitsAStory() {
    Story childhood = story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    story("进厂当了工人，跟着师傅学车床，一干就是十年。");
    service.generate("u1", book.id());

    assertThatThrownBy(() -> service.revise("u1", book.id(), 1, List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "童年", List.of(childhood.id())),
        new OutlineService.ChapterEdit(OutlineTheme.CAREER, "职业", List.of()))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(outlines.findLatest(book.id()).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  void reviseRejectsMixedStoryLayoutPresence() {
    Story childhood = story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    story("进厂当了工人，跟着师傅学车床，一干就是十年。");
    service.generate("u1", book.id());

    assertThatThrownBy(() -> service.revise("u1", book.id(), 1, List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "童年", List.of(childhood.id())),
        new OutlineService.ChapterEdit(OutlineTheme.CAREER, "职业"))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThat(outlines.findLatest(book.id()).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  void reviseRejectsStaleBaseVersionWithoutChangingLatest() {
    story("小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼。");
    Outline first = service.generate("u1", book.id());
    Outline second = service.revise("u1", book.id(), first.version(), List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "第二版童年")));

    assertThatThrownBy(() -> service.revise("u1", book.id(), first.version(), List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "过期草稿"))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.OUTLINE_VERSION_CONFLICT);
    Outline latest = outlines.findLatest(book.id()).orElseThrow();
    assertThat(latest.version()).isEqualTo(second.version());
    assertThat(latest.chapters()).extracting(n -> n.title()).containsExactly("第二版童年");
  }

  private Story story(String content) {
    Story story = new Story(UUID.randomUUID().toString(), book.id(), "u1", content,
        StoryStatus.DRAFT, content.length(), NOW, NOW);
    stories.save(story);
    return story;
  }

  static class InMemoryOutlineRepository implements OutlineRepository {

    private final Map<String, Outline> outlines = new LinkedHashMap<>();

    @Override
    public void save(Outline outline) {
      outlines.put(outline.bookId() + "#" + outline.version(), outline);
    }

    @Override
    public Optional<Outline> find(String bookId, int version) {
      return Optional.ofNullable(outlines.get(bookId + "#" + version));
    }

    @Override
    public Optional<Outline> findLatest(String bookId) {
      return outlines.values().stream()
          .filter(o -> o.bookId().equals(bookId))
          .max((a, b) -> Integer.compare(a.version(), b.version()));
    }

    @Override
    public int nextVersion(String bookId) {
      return findLatest(bookId).map(o -> o.version() + 1).orElse(1);
    }
  }
}
