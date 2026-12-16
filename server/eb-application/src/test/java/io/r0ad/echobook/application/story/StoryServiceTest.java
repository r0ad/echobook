package io.r0ad.echobook.application.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.application.book.InMemoryBookRepository;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StoryServiceTest {

  private InMemoryBookRepository books;
  private InMemoryStoryRepository stories;
  private StoryService service;
  private Book book;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    stories = new InMemoryStoryRepository();
    service = new StoryService(stories, new BookService(books, InMemoryBookRepository.fixedClock()),
        InMemoryBookRepository.fixedClock());
    book = books.seed("给妈妈的书", "u1");
  }

  @Test
  void savesDraftWithComputedWordCount() {
    Story story = service.add(book.id(), "u1", "  小时候家里有一台缝纫机，妈妈总在灯下踩踏板。  ", StoryStatus.DRAFT);

    assertThat(story.status()).isEqualTo(StoryStatus.DRAFT);
    assertThat(story.wordCount()).isEqualTo(story.content().length());
    assertThat(stories.findByBookId(book.id())).hasSize(1);
  }

  @Test
  void rejectsTooShortContent() {
    assertThatThrownBy(() -> service.add(book.id(), "u1", "太短", StoryStatus.DRAFT))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.STORY_TOO_SHORT);
  }

  @Test
  void rejectsNonMember() {
    assertThatThrownBy(() -> service.add(book.id(), "u2", "一二三四五六七八九十一二三四五六七八九十", StoryStatus.DRAFT))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void listsByBookForMember() {
    service.add(book.id(), "u1", "一二三四五六七八九十一二三四五六七八九十", StoryStatus.DONE);

    assertThat(service.list(book.id(), "u1")).hasSize(1);
  }

  @Test
  void repeatedIdempotencyKeyReturnsOriginalStoryWithoutDuplicating() {
    String content = "offline retry should never create a second story entry";

    Story first = service.add(book.id(), "u1", content, StoryStatus.DRAFT, "retry-1");
    Story second = service.add(book.id(), "u1", content, StoryStatus.DRAFT, "retry-1");

    assertThat(second.id()).isEqualTo(first.id());
    assertThat(stories.findByBookId(book.id())).hasSize(1);
  }
}
