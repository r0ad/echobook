package io.r0ad.echobook.application.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.BookStatus;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineNode;
import io.r0ad.echobook.domain.outline.OutlineRepository;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Instant;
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

  private InMemoryBookRepository books;
  private InMemoryStoryRepository stories;
  private InMemoryOutlineRepository outlines;
  private CapturingRenderer renderer;
  private PreviewService service;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    stories = new InMemoryStoryRepository();
    outlines = new InMemoryOutlineRepository();
    renderer = new CapturingRenderer();

    books.save(new Book(BOOK_ID, "我的一生", "口述回忆录", "给家人留一份",
        USER, BookStatus.DRAFTING, NOW, NOW));
    books.addMember(new BookMember(BOOK_ID, USER, MemberRole.OWNER, NOW));

    String childhood = "小时候，我跟着父亲去城南电影院看电影，那天下着小雨。";
    String career = "进厂当了工人，跟着师傅学车床，一干就是十年，后来还带过两个徒弟。";
    stories.save(story("s-1", childhood));
    stories.save(story("s-2", career));

    OutlineNode chapter1 = OutlineNode.chapter(BOOK_ID, 1, OutlineTheme.CHILDHOOD, 1, NOW);
    OutlineNode chapter2 = OutlineNode.chapter(BOOK_ID, 1, OutlineTheme.CAREER, 2, NOW);
    outlines.save(new Outline(BOOK_ID, 1, List.of(
        chapter1, chapter2,
        OutlineNode.story(BOOK_ID, 1, chapter1.id(), "s-1", 1, NOW),
        OutlineNode.story(BOOK_ID, 1, chapter2.id(), "s-2", 1, NOW)
    ), NOW));

    service = new PreviewService(books, stories, outlines, renderer);
  }

  @Test
  void rejectsNonMember() {
    assertThatThrownBy(() -> service.render("stranger", BOOK_ID))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThat(renderer.lastInput).isNull();
  }

  @Test
  void rejectsUnknownBook() {
    assertThatThrownBy(() -> service.render(USER, "missing"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void requiresOutline() {
    outlines.clear();
    assertThatThrownBy(() -> service.render(USER, BOOK_ID))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.PREVIEW_REQUIRES_OUTLINE);
  }

  @Test
  void assemblesChaptersAndStoriesInOrder() {
    PreviewResult result = service.render(USER, BOOK_ID);

    assertThat(result.pages()).isEqualTo(3);
    assertThat(renderer.lastInput.title()).isEqualTo("我的一生");
    assertThat(renderer.lastInput.subtitle()).isEqualTo("口述回忆录");
    assertThat(renderer.lastInput.chapters()).hasSize(2);
    assertThat(renderer.lastInput.chapters().get(0).themeLabel()).isEqualTo("童年");
    assertThat(renderer.lastInput.chapters().get(0).stories()).hasSize(1);
    assertThat(renderer.lastInput.chapters().get(0).stories().get(0).body())
        .contains("城南电影院");
    assertThat(renderer.lastInput.chapters().get(1).themeLabel()).isEqualTo("职业");
    assertThat(renderer.lastInput.chapters().get(1).stories().get(0).body())
        .contains("学车床");
  }

  @Test
  void isReadOnly() {
    books.writes = 0;
    stories.writes = 0;
    outlines.writes = 0;

    service.render(USER, BOOK_ID);
    assertThat(books.writes).isZero();
    assertThat(stories.writes).isZero();
    assertThat(outlines.writes).isZero();
  }

  private Story story(String id, String content) {
    return new Story(id, BOOK_ID, USER, content, StoryStatus.DRAFT, content.length(), NOW, NOW);
  }

  private static final class CapturingRenderer implements PreviewRenderer {
    PreviewBook lastInput;

    @Override
    public PreviewResult render(PreviewBook book) {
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
