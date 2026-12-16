package io.r0ad.echobook.application.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.application.book.InMemoryBookRepository;
import io.r0ad.echobook.application.story.InMemoryStoryRepository;
import io.r0ad.echobook.application.story.StoryService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.memory.CandidateMemory;
import io.r0ad.echobook.domain.memory.ExtractionInput;
import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryExtractor;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryType;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MemoryServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-25T03:00:00Z");
  private static final String CONTENT = "小时候父亲带我去城南电影院看电影，那天下着小雨。";

  private InMemoryBookRepository bookRepository;
  private InMemoryStoryRepository storyRepository;
  private InMemoryMemoryRepository memoryRepository;
  private BookService bookService;
  private StoryService storyService;
  private Book book;
  private Story story;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    bookRepository = new InMemoryBookRepository();
    storyRepository = new InMemoryStoryRepository();
    memoryRepository = new InMemoryMemoryRepository();
    bookService = new BookService(bookRepository, clock);
    storyService = new StoryService(storyRepository, bookService, clock);
    book = bookService.create("u1", "我的一生", null, null);
    story = storyService.add(book.id(), "u1", CONTENT, StoryStatus.DRAFT);
  }

  @Test
  void extractsCandidatesWithQuoteFromStory() {
    MemoryExtractor extractor = input -> List.of(
        new CandidateMemory(MemoryType.PERSON, "父亲", "小时候父亲带我去城南电影院看电影"),
        new CandidateMemory(MemoryType.PLACE, "城南电影院", "小时候父亲带我去城南电影院看电影"));
    MemoryService service = service(extractor);

    List<Memory> memories = service.extract("u1", story.id());

    assertThat(memories).hasSize(2);
    assertThat(memories).allSatisfy(m -> {
      assertThat(m.status()).isEqualTo(MemoryStatus.PENDING);
      assertThat(m.bookId()).isEqualTo(book.id());
      assertThat(CONTENT).contains(m.quote());
    });
  }

  @Test
  void skipsCandidateWhoseQuoteIsNotInStory() {
    MemoryExtractor extractor =
        input -> List.of(new CandidateMemory(MemoryType.PERSON, "母亲", "母亲在家做饭"));
    MemoryService service = service(extractor);

    assertThat(service.extract("u1", story.id())).isEmpty();
    assertThat(memoryRepository.listByStory(story.id())).isEmpty();
  }

  @Test
  void repeatedExtractionKeepsExistingStatusAndDoesNotDuplicate() {
    MemoryExtractor extractor = input ->
        List.of(new CandidateMemory(MemoryType.PLACE, "城南电影院", "小时候父亲带我去城南电影院看电影"));
    MemoryService service = service(extractor);
    Memory first = service.extract("u1", story.id()).get(0);
    service.confirm("u1", first.id());

    List<Memory> again = service.extract("u1", story.id());

    assertThat(again).hasSize(1);
    assertThat(again.get(0).status()).isEqualTo(MemoryStatus.CONFIRMED);
    assertThat(memoryRepository.listByStory(story.id())).hasSize(1);
  }

  @Test
  void confirmAndDismissAreIdempotent() {
    MemoryExtractor extractor = input ->
        List.of(new CandidateMemory(MemoryType.PERSON, "父亲", "小时候父亲带我去城南电影院看电影"));
    MemoryService service = service(extractor);
    Memory memory = service.extract("u1", story.id()).get(0);

    Memory confirmed = service.confirm("u1", memory.id());
    Memory confirmedAgain = service.confirm("u1", memory.id());

    assertThat(confirmed.status()).isEqualTo(MemoryStatus.CONFIRMED);
    assertThat(confirmedAgain.status()).isEqualTo(MemoryStatus.CONFIRMED);
    assertThat(service.dismiss("u1", memory.id()).status()).isEqualTo(MemoryStatus.DISMISSED);
    assertThat(service.dismiss("u1", memory.id()).status()).isEqualTo(MemoryStatus.DISMISSED);
  }

  @Test
  void defaultListExcludesDismissed() {
    MemoryExtractor extractor = input -> List.of(
        new CandidateMemory(MemoryType.PERSON, "父亲", "小时候父亲带我去城南电影院看电影"),
        new CandidateMemory(MemoryType.PLACE, "城南电影院", "小时候父亲带我去城南电影院看电影"));
    MemoryService service = service(extractor);
    List<Memory> memories = service.extract("u1", story.id());
    service.confirm("u1", memories.get(0).id());
    service.dismiss("u1", memories.get(1).id());

    assertThat(service.list("u1", book.id(), null))
        .extracting(Memory::status)
        .containsExactly(MemoryStatus.CONFIRMED);
    assertThat(service.list("u1", book.id(), List.of(MemoryStatus.DISMISSED))).hasSize(1);
  }

  @Test
  void nonMemberCannotExtractOrList() {
    MemoryService service = service(input -> List.of());

    assertThatThrownBy(() -> service.extract("u2", story.id()))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> service.list("u2", book.id(), null))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void unknownStoryIsNotFound() {
    MemoryService service = service(input -> List.of());

    assertThatThrownBy(() -> service.extract("u1", "missing-story"))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void detectsConflictingValuesInSameSlotAndHumanChoiceDismissesOther() {
    MemoryService service = service(input -> List.of());
    Memory first = memoryRepository.save(new Memory("m1", book.id(), story.id(), MemoryType.PLACE,
        "杭州", "出生地", "我出生在杭州", MemoryStatus.CONFIRMED, NOW, NOW));
    Memory second = memoryRepository.save(new Memory("m2", book.id(), story.id(), MemoryType.PLACE,
        "上海", "出生地", "我出生在上海", MemoryStatus.PENDING, NOW, NOW));

    var conflicts = service.conflicts("u1", book.id());
    assertThat(conflicts).hasSize(1);
    assertThat(conflicts.get(0).normalizedValue()).isEqualTo("出生地");
    assertThat(conflicts.get(0).memories()).extracting(Memory::id).containsExactly("m1", "m2");

    Memory winner = service.resolveConflict("u1", second.id());
    assertThat(winner.id()).isEqualTo("m2");
    assertThat(winner.status()).isEqualTo(MemoryStatus.CONFIRMED);
    assertThat(memoryRepository.findById(first.id()).orElseThrow().status())
        .isEqualTo(MemoryStatus.DISMISSED);
    assertThat(service.conflicts("u1", book.id())).isEmpty();
  }

  @Test
  void nonMemberCannotInspectConflicts() {
    MemoryService service = service(input -> List.of());
    assertThatThrownBy(() -> service.conflicts("u2", book.id()))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void extractsRealConflictingFatherNamesIntoConflictGroup() {
    MemoryService service = service(new RuleBasedMemoryExtractor());
    Story namedOne = storyService.add(book.id(), "u1", "我的父亲叫张伟，他是个温和的人，总爱笑。", StoryStatus.DRAFT);
    Story namedTwo = storyService.add(book.id(), "u1", "我的父亲叫李明，他每天清早都去附近的公园散步，身体一直很好。", StoryStatus.DRAFT);
    service.extract("u1", namedOne.id());
    service.extract("u1", namedTwo.id());

    var groups = service.conflicts("u1", book.id());
    assertThat(groups).filteredOn(g -> g.normalizedValue().equals("父亲"))
        .singleElement()
        .satisfies(g -> assertThat(g.memories()).extracting(Memory::value).containsExactly("张伟", "李明"));
  }

  @Test
  void extractsConflictingBirthYearsIntoConflictGroup() {
    MemoryService service = service(new RuleBasedMemoryExtractor());
    Story first = storyService.add(book.id(), "u1", "我出生在1958年的春天，家门口有一棵老槐树。", StoryStatus.DRAFT);
    Story second = storyService.add(book.id(), "u1", "材料上写的是出生于1960年，这件事我一直记得。", StoryStatus.DRAFT);
    service.extract("u1", first.id());
    service.extract("u1", second.id());

    assertThat(service.conflicts("u1", book.id()))
        .filteredOn(g -> g.normalizedValue().equals("出生年份"))
        .singleElement()
        .satisfies(g -> assertThat(g.memories()).extracting(Memory::value).containsExactly("1958年", "1960年"));
  }

  @Test
  void extractsConflictingBirthplacesIntoConflictGroup() {
    MemoryService service = service(new RuleBasedMemoryExtractor());
    Story first = storyService.add(book.id(), "u1", "我出生在杭州的边上，家门口有一条小河，夏天很凉快。", StoryStatus.DRAFT);
    Story second = storyService.add(book.id(), "u1", "母亲说老家在上海的郊区，后来全家一起搬走了。", StoryStatus.DRAFT);
    service.extract("u1", first.id());
    service.extract("u1", second.id());

    assertThat(service.conflicts("u1", book.id()))
        .filteredOn(g -> g.normalizedValue().equals("出生地"))
        .singleElement()
        .satisfies(g -> assertThat(g.memories()).extracting(Memory::value).containsExactly("杭州", "上海"));
  }

  private MemoryService service(MemoryExtractor extractor) {
    return new MemoryService(bookService, storyRepository, memoryRepository, extractor,
        Clock.fixed(NOW, ZoneOffset.UTC));
  }
}
