package io.r0ad.echobook.application.book;

import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftRepository;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryRepository;
import io.r0ad.echobook.domain.outline.OutlineRepository;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 成员可把自己的书导出为结构化档案，不修改任何服务端数据。 */
public class BookExportService {
  private final BookService books;
  private final BookRepository bookRepository;
  private final StoryRepository stories;
  private final MemoryRepository memories;
  private final DraftRepository drafts;
  private final OutlineRepository outlines;
  private final Clock clock;

  public BookExportService(
      BookService books,
      BookRepository bookRepository,
      StoryRepository stories,
      MemoryRepository memories,
      DraftRepository drafts,
      OutlineRepository outlines,
      Clock clock) {
    this.books = books;
    this.bookRepository = bookRepository;
    this.stories = stories;
    this.memories = memories;
    this.drafts = drafts;
    this.outlines = outlines;
    this.clock = clock;
  }

  public BookExport export(String bookId, String userId) {
    Book book = books.getForMember(bookId, userId);
    List<Story> allStories = stories.findByBookId(bookId);
    Map<String, List<DraftWithParagraphs>> draftsByStory = new LinkedHashMap<>();
    for (Story story : allStories) {
      List<DraftWithParagraphs> versions = drafts.listByStory(story.id()).stream()
          .map(draft -> drafts.findById(draft.id()).orElseThrow())
          .toList();
      draftsByStory.put(story.id(), versions);
    }
    return new BookExport(
        1,
        Instant.now(clock),
        book,
        allStories,
        memories.listByBook(bookId, EnumSet.allOf(MemoryStatus.class)),
        outlines.findLatest(bookId).orElse(null),
        draftsByStory);
  }
}
