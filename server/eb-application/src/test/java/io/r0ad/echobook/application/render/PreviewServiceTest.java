package io.r0ad.echobook.application.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.draft.FinalSelectionService;
import io.r0ad.echobook.application.draft.InMemoryDraftRepository;
import io.r0ad.echobook.application.draft.InMemoryStoryConfirmationRepository;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.BookStatus;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.FinalSource;
import io.r0ad.echobook.domain.draft.StoryConfirmation;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineNode;
import io.r0ad.echobook.domain.outline.OutlineRepository;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PreviewServiceTest {

  private static final String USER = "user-1";
  private static final String BOOK_ID = "book-1";
  private static final Instant NOW = Instant.parse("2026-11-25T00:00:00Z");
  private static final String CHILDHOOD = "小时候，我跟着父亲去城南电影院看电影，那天下着小雨。";
  private static final String CAREER = "进厂当了工人，跟着师傅学车床，一干就是十年，后来还带过两个徒弟。";
  private static final String V1_TITLE = "旧标题：那年电影院";
  private static final List<String> V1_PARAGRAPHS =
      List.of("旧版第一段：只留在旧稿里。", "旧版第二段：散场后走回家。");
  private static final String V2_TITLE = "雨中的电影院";
  private static final List<String> V2_PARAGRAPHS =
      List.of(
          "新版第一段：父亲撑着伞，带我去城南电影院。",
          "新版第二段：银幕亮起来时，雨声还在窗外。",
          "新版第三段：散场后，我们踩着水洼回家。");

  private InMemoryBookRepository books;
  private InMemoryStoryRepository stories;
  private InMemoryOutlineRepository outlines;
  private InMemoryDraftRepository drafts;
  private InMemoryStoryConfirmationRepository confirmations;
  private FinalSelectionService finals;
  private CapturingRenderer renderer;
  private PreviewService service;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    stories = new InMemoryStoryRepository();
    outlines = new InMemoryOutlineRepository();
    drafts = new InMemoryDraftRepository();
    confirmations = new InMemoryStoryConfirmationRepository();
    renderer = new CapturingRenderer();

    books.save(new Book(BOOK_ID, "我的一生", "口述回忆录", "给家人留一份",
        USER, BookStatus.DRAFTING, NOW, NOW));
    books.addMember(new BookMember(BOOK_ID, USER, MemberRole.OWNER, NOW));

    stories.save(story("s-1", CHILDHOOD));
    stories.save(story("s-2", CAREER));

    OutlineNode chapter1 = OutlineNode.chapter(BOOK_ID, 1, OutlineTheme.CHILDHOOD, 1, NOW);
    OutlineNode chapter2 = OutlineNode.chapter(BOOK_ID, 1, OutlineTheme.CAREER, 2, NOW);
    outlines.save(new Outline(BOOK_ID, 1, List.of(
        chapter1, chapter2,
        OutlineNode.story(BOOK_ID, 1, chapter1.id(), "s-1", 1, NOW),
        OutlineNode.story(BOOK_ID, 1, chapter2.id(), "s-2", 1, NOW)
    ), NOW));

    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    finals = new FinalSelectionService(books, stories, drafts, confirmations, clock);
    service = new PreviewService(books, stories, outlines, finals, renderer);
  }

  @Test
  void rejectsNonMember() {
    confirmations.appendIfAbsent(badConfirmation());

    assertThatThrownBy(() -> service.render("stranger", BOOK_ID))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThat(renderer.calls).isZero();
  }

  @Test
  void rejectsUnknownBook() {
    assertThatThrownBy(() -> service.render(USER, "missing"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThat(renderer.calls).isZero();
  }

  @Test
  void requiresOutlineEvenWhenConfirmationReferenceIsBroken() {
    confirmations.appendIfAbsent(badConfirmation());
    outlines.clear();

    assertThatThrownBy(() -> service.render(USER, BOOK_ID))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.PREVIEW_REQUIRES_OUTLINE);
    assertThat(renderer.calls).isZero();
  }

  @Test
  void assemblesChaptersAndUnconfirmedStoriesInOrder() {
    PreviewResult result = service.render(USER, BOOK_ID);

    assertThat(result.pages()).isEqualTo(3);
    assertThat(result.unoutlinedStories()).isZero();
    assertThat(renderer.lastInput.title()).isEqualTo("我的一生");
    assertThat(renderer.lastInput.subtitle()).isEqualTo("口述回忆录");
    assertThat(renderer.lastInput.chapters()).hasSize(2);
    assertThat(renderer.lastInput.chapters().get(0).themeLabel()).isEqualTo("童年");
    assertThat(renderer.lastInput.chapters().get(0).stories()).hasSize(1);
    PreviewStory first = renderer.lastInput.chapters().get(0).stories().get(0);
    assertThat(first.paragraphs()).containsExactly(CHILDHOOD);
    assertThat(first.photoCount()).isZero();
    assertThat(renderer.lastInput.chapters().get(1).themeLabel()).isEqualTo("职业");
    PreviewStory second = renderer.lastInput.chapters().get(1).stories().get(0);
    assertThat(second.paragraphs()).containsExactly(CAREER);
    assertThat(confirmations.all()).isEmpty();
  }

  @Test
  void appendsUnoutlinedStoriesAsReadOnlyTrailingChapter() {
    stories.save(story("s-3", "后来我学会了修收音机，邻居们常把坏机器送到家里来。"));
    stories.save(story("s-4", "退休以后，我在阳台上种了两盆茉莉，夏天一开窗就是香的。"));
    seedDraft("d-s3-v1", "s-3", 1, "修收音机", List.of("后来我学会了修收音机。"));
    finals.confirm(USER, BOOK_ID, "s-3", "DRAFT", "d-s3-v1");
    List<StoryConfirmation> confirmationsBefore = confirmations.all();
    Outline outlineBefore = outlines.findLatest(BOOK_ID).orElseThrow();

    PreviewResult result = service.render(USER, BOOK_ID);

    assertThat(result.unoutlinedStories()).isEqualTo(2);
    assertThat(renderer.lastInput.chapters()).hasSize(3);
    PreviewChapter trailing = renderer.lastInput.chapters().get(2);
    assertThat(trailing.themeLabel()).isEqualTo("尚未编入目录");
    assertThat(trailing.title()).isEqualTo("尚未编入目录");
    assertThat(trailing.stories()).extracting(PreviewStory::title)
        .containsExactly("修收音机", "退休以后，我在阳台上种了两盆茉莉，夏天一开窗就是");
    assertThat(trailing.stories().get(0).paragraphs())
        .containsExactly("后来我学会了修收音机。");
    assertThat(trailing.stories().get(1).paragraphs())
        .containsExactly("退休以后，我在阳台上种了两盆茉莉，夏天一开窗就是香的。");
    assertThat(confirmations.all()).isEqualTo(confirmationsBefore);
    assertThat(outlines.findLatest(BOOK_ID)).contains(outlineBefore);
  }

  @Test
  void usesConfirmedDraftTitleAndParagraphsInsteadOfOriginalOrOlderDrafts() {
    seedDraft("d-v1", "s-1", 1, V1_TITLE, V1_PARAGRAPHS);
    seedDraft("d-v2", "s-1", 2, V2_TITLE, V2_PARAGRAPHS);
    finals.confirm(USER, BOOK_ID, "s-1", "DRAFT", "d-v2");
    List<StoryConfirmation> before = confirmations.all();

    service.render(USER, BOOK_ID);

    PreviewStory first = renderer.lastInput.chapters().get(0).stories().get(0);
    assertThat(first.title()).isEqualTo(V2_TITLE);
    assertThat(first.paragraphs()).containsExactlyElementsOf(V2_PARAGRAPHS);
    assertThat(first.paragraphs())
        .allSatisfy(paragraph -> assertThat(paragraph).doesNotContain("旧版"));
    assertThat(first.paragraphs()).doesNotContain(CHILDHOOD);
    PreviewStory second = renderer.lastInput.chapters().get(1).stories().get(0);
    assertThat(second.paragraphs()).containsExactly(CAREER);
    assertThat(confirmations.all()).isEqualTo(before);
  }

  @Test
  void confirmedOriginalUsesStoryTextAndIgnoresExistingDraft() {
    seedDraft("d-v1", "s-1", 1, V1_TITLE, V1_PARAGRAPHS);
    finals.confirm(USER, BOOK_ID, "s-1", "ORIGINAL", null);
    List<StoryConfirmation> before = confirmations.all();

    service.render(USER, BOOK_ID);

    PreviewStory first = renderer.lastInput.chapters().get(0).stories().get(0);
    assertThat(first.title()).isEqualTo("小时候，我跟着父亲去城南电影院看电影，那天下着小");
    assertThat(first.paragraphs()).containsExactly(CHILDHOOD);
    assertThat(first.paragraphs()).doesNotContain(V1_PARAGRAPHS.get(0));
    assertThat(confirmations.all()).isEqualTo(before);
    assertThat(before).singleElement().satisfies(row -> {
      assertThat(row.source()).isEqualTo(FinalSource.ORIGINAL);
      assertThat(row.draftId()).isNull();
    });
  }

  @Test
  void unconfirmedStoryStillUsesOriginalEvenWhenDraftExists() {
    seedDraft("d-v1", "s-1", 1, V1_TITLE, V1_PARAGRAPHS);

    service.render(USER, BOOK_ID);

    PreviewStory first = renderer.lastInput.chapters().get(0).stories().get(0);
    assertThat(first.paragraphs()).containsExactly(CHILDHOOD);
    assertThat(first.paragraphs()).noneMatch(paragraph -> paragraph.contains("旧版"));
    assertThat(confirmations.all()).isEmpty();
  }

  @Test
  void rejectsUnavailableConfirmedDraftBeforeRendering() {
    confirmations.appendIfAbsent(badConfirmation());
    List<StoryConfirmation> before = confirmations.all();

    assertThatThrownBy(() -> service.render(USER, BOOK_ID))
        .isInstanceOf(BusinessException.class)
        .satisfies(error -> {
          BusinessException business = (BusinessException) error;
          assertThat(business.errorCode()).isEqualTo(ErrorCode.FINAL_DRAFT_UNAVAILABLE);
          assertThat(business.getMessage()).isEqualTo("已确认的成稿暂不可用，请重新确认");
        });
    assertThat(renderer.calls).isZero();
    assertThat(renderer.lastInput).isNull();
    assertThat(confirmations.all()).isEqualTo(before);
  }

  @Test
  void rejectsUnavailableConfirmedDraftOfStoryOutsideOutlineBeforeRendering() {
    stories.save(story("s-outside", "那天我只是在院子里坐了很久，什么也没说。"));
    confirmations.appendIfAbsent(
        new StoryConfirmation(
            "c-outside", BOOK_ID, "s-outside", 1, FinalSource.DRAFT, "missing-draft", USER, NOW));
    List<StoryConfirmation> before = confirmations.all();

    assertThatThrownBy(() -> service.render(USER, BOOK_ID))
        .isInstanceOf(BusinessException.class)
        .satisfies(error -> {
          BusinessException business = (BusinessException) error;
          assertThat(business.errorCode()).isEqualTo(ErrorCode.FINAL_DRAFT_UNAVAILABLE);
          assertThat(business.getMessage()).isEqualTo("已确认的成稿暂不可用，请重新确认");
        });
    assertThat(renderer.calls).isZero();
    assertThat(renderer.lastInput).isNull();
    assertThat(confirmations.all()).isEqualTo(before);
  }

  @Test
  void isReadOnlyForBooksStoriesOutlinesDraftsAndConfirmations() {
    seedDraft("d-v2", "s-1", 2, V2_TITLE, V2_PARAGRAPHS);
    finals.confirm(USER, BOOK_ID, "s-1", "DRAFT", "d-v2");
    List<StoryConfirmation> confirmationsBefore = confirmations.all();
    List<Draft> draftsBefore = drafts.listByStory("s-1");
    books.writes = 0;
    stories.writes = 0;
    outlines.writes = 0;

    service.render(USER, BOOK_ID);

    assertThat(books.writes).isZero();
    assertThat(stories.writes).isZero();
    assertThat(outlines.writes).isZero();
    assertThat(confirmations.all()).isEqualTo(confirmationsBefore);
    assertThat(drafts.listByStory("s-1")).isEqualTo(draftsBefore);
  }

  private StoryConfirmation badConfirmation() {
    return new StoryConfirmation(
        "c-bad", BOOK_ID, "s-1", 1, FinalSource.DRAFT, "missing-draft", USER, NOW);
  }

  private void seedDraft(
      String draftId, String storyId, int version, String title, List<String> paragraphs) {
    Draft draft =
        new Draft(draftId, BOOK_ID, storyId, version, title, DraftStatus.DRAFT, "manual", NOW);
    List<DraftParagraph> rows = new ArrayList<>();
    for (int index = 0; index < paragraphs.size(); index++) {
      String text = paragraphs.get(index);
      rows.add(
          DraftParagraph.of(
              draftId + "-p" + (index + 1), draftId, index + 1, text, text, false, NOW));
    }
    drafts.save(draft, rows);
  }

  private Story story(String id, String content) {
    return new Story(id, BOOK_ID, USER, content, StoryStatus.DRAFT, content.length(), NOW, NOW);
  }

  private static final class CapturingRenderer implements PreviewRenderer {
    PreviewBook lastInput;
    int calls;

    @Override
    public PreviewResult render(PreviewBook book) {
      calls++;
      lastInput = book;
      return new PreviewResult(new byte[] {1, 2, 3}, 3);
    }
  }

  private static final class InMemoryBookRepository implements BookRepository {
    private final Map<String, Book> saved = new LinkedHashMap<>();
    private final Map<String, BookMember> members = new LinkedHashMap<>();
    int writes;

    @Override
    public void save(Book book) {
      writes++;
      saved.put(book.id(), book);
    }

    @Override
    public Optional<Book> findById(String bookId) {
      return Optional.ofNullable(saved.get(bookId));
    }

    @Override
    public List<Book> findByMember(String userId) {
      return saved.values().stream()
          .filter(b -> members.containsKey(b.id() + "#" + userId))
          .toList();
    }

    @Override
    public void addMember(BookMember member) {
      writes++;
      members.put(member.bookId() + "#" + member.userId(), member);
    }

    @Override
    public boolean isMember(String bookId, String userId) {
      return members.containsKey(bookId + "#" + userId);
    }

    @Override
    public Optional<MemberRole> roleOf(String bookId, String userId) {
      return Optional.ofNullable(members.get(bookId + "#" + userId)).map(BookMember::role);
    }
  }

  private static final class InMemoryStoryRepository implements StoryRepository {
    private final Map<String, Story> saved = new LinkedHashMap<>();
    int writes;

    @Override
    public void save(Story story) {
      writes++;
      saved.put(story.id(), story);
    }

    @Override
    public Optional<Story> findById(String storyId) {
      return Optional.ofNullable(saved.get(storyId));
    }

    @Override
    public List<Story> findByBookId(String bookId) {
      return new ArrayList<>(saved.values());
    }
  }

  private static final class InMemoryOutlineRepository implements OutlineRepository {
    private final Map<String, Outline> saved = new LinkedHashMap<>();
    int writes;

    @Override
    public void save(Outline outline) {
      writes++;
      saved.put(outline.bookId() + "#" + outline.version(), outline);
    }

    @Override
    public Optional<Outline> find(String bookId, int version) {
      return Optional.ofNullable(saved.get(bookId + "#" + version));
    }

    @Override
    public Optional<Outline> findLatest(String bookId) {
      return saved.values().stream()
          .filter(o -> o.bookId().equals(bookId))
          .max(java.util.Comparator.comparingInt(Outline::version));
    }

    @Override
    public int nextVersion(String bookId) {
      return findLatest(bookId).map(o -> o.version() + 1).orElse(1);
    }

    void clear() {
      saved.clear();
    }
  }
}
